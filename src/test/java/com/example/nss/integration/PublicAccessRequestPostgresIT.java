package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.shared.exception.IdempotencyConflictException;
import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.shared.service.MailService;
import com.example.nss.user.dto.request.AccessDecisionRequest;
import com.example.nss.user.dto.request.AccessRequestRequest;
import com.example.nss.user.dto.response.AccessRequestStatusResponse;
import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.AccessRequestRepository;
import com.example.nss.user.repository.UserRepository;
import com.example.nss.user.service.AccessRequestService;
import com.example.nss.user.service.StepUpProofService;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublicAccessRequestPostgresIT {
  private static final String TEST_OUTBOX_SECRET = "public-access-integration-secret";

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("fixtures/nss-schema/app.sql");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbc;
  @Autowired AccessRequestService accessRequests;
  @Autowired UserRepository users;
  @MockitoSpyBean AccessRequestRepository repository;
  @MockitoBean AuthRateLimiter rateLimiter;
  @MockitoBean MailService mailService;
  @MockitoBean StepUpProofService stepUpProofs;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("analytics.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("analytics.datasource.username", POSTGRES::getUsername);
    registry.add("analytics.datasource.password", POSTGRES::getPassword);
    registry.add("spring.docker.compose.enabled", () -> false);
    registry.add("nss.outbox.payload-secret", () -> TEST_OUTBOX_SECRET);
  }

  @Test
  void creates256BitVerificationTokenStoredAsHashAndEncryptedForEmailOnly() {
    var submission =
        accessRequests.submit(
            new AccessRequestRequest(
                "Ana Silva",
                "ana@nss.test",
                "Consulta epidemiológica",
                List.of("map.human.view"),
                true,
                true),
            java.util.UUID.randomUUID().toString());
    String ciphertext =
        jdbc.queryForObject(
            "SELECT payload->>'tokenCiphertext' FROM messaging.outbox WHERE template_key='access-request-verify'",
            String.class);
    String rawToken =
        com.example.nss.shared.service.OutboxPayloadCrypto.decrypt(TEST_OUTBOX_SECRET, ciphertext);
    String hash =
        jdbc.queryForObject(
                "SELECT token_hash FROM identity.one_time_tokens WHERE purpose='VERIFY_EMAIL'",
                String.class)
            .trim();
    org.junit.jupiter.api.Assertions.assertEquals(43, rawToken.length());
    org.junit.jupiter.api.Assertions.assertEquals(
        32, java.util.Base64.getUrlDecoder().decode(rawToken).length);
    org.junit.jupiter.api.Assertions.assertEquals(sha256(rawToken), hash);
    org.junit.jupiter.api.Assertions.assertFalse(ciphertext.contains(rawToken));
    org.junit.jupiter.api.Assertions.assertEquals(43, submission.trackingSecret().length());
  }

  @Test
  void publicSubmissionReplaysOnlyForTheSameKeyAndPayload() throws Exception {
    String key = UUID.randomUUID().toString();
    String payload =
        "{\"name\":\"Replay User\",\"email\":\"replay@nss.test\","
            + "\"reason\":\"Solicitação de acesso epidemiológico\","
            + "\"requestedPermissions\":[\"map.human.view\"],"
            + "\"reviewConfirmed\":true,\"privacyNoticeAcknowledged\":true}";
    var first =
        mockMvc
            .perform(
                post("/api/public/access-requests")
                    .header("Idempotency-Key", key)
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload))
            .andExpect(status().isAccepted())
            .andReturn();

    var replay =
        mockMvc
            .perform(
                post("/api/public/access-requests")
                    .header("Idempotency-Key", key)
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload))
            .andExpect(status().isAccepted())
            .andReturn();

    assertEquals(
        first.getResponse().getContentAsString(), replay.getResponse().getContentAsString());
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM identity.access_requests WHERE email_normalized='replay@nss.test'",
            Integer.class));
    mockMvc
        .perform(
            post("/api/public/access-requests")
                .header("Idempotency-Key", key)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload.replace("acesso epidemiológico", "acesso animal")))
        .andExpect(status().isConflict());
  }

  @BeforeEach
  void schema() {
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS identity");
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS messaging");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS identity.access_requests (id UUID PRIMARY KEY, request_code VARCHAR(32) NOT NULL UNIQUE, email_normalized VARCHAR(254) NOT NULL, applicant_name VARCHAR(150) NOT NULL, justification TEXT NOT NULL, desired_role VARCHAR(40), requested_permissions TEXT[] NOT NULL DEFAULT '{}', approved_permissions TEXT[] NOT NULL DEFAULT '{}', status VARCHAR(24) NOT NULL, submitted_at TIMESTAMPTZ NOT NULL DEFAULT now(), verified_at TIMESTAMPTZ, decided_at TIMESTAMPTZ, public_decision VARCHAR(24), internal_reason TEXT, user_id BIGINT, version BIGINT NOT NULL DEFAULT 0)");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS identity.one_time_tokens (id UUID PRIMARY KEY, purpose VARCHAR(40) NOT NULL, subject_id VARCHAR(80) NOT NULL, token_hash CHAR(64) NOT NULL UNIQUE, email_normalized VARCHAR(254), created_at TIMESTAMPTZ NOT NULL DEFAULT now(), expires_at TIMESTAMPTZ NOT NULL, consumed_at TIMESTAMPTZ, revoked_at TIMESTAMPTZ)");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS identity.roles (id SMALLINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, code VARCHAR(40) UNIQUE NOT NULL, name VARCHAR(90) NOT NULL)");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS identity.user_roles (user_id BIGINT NOT NULL, role_id SMALLINT NOT NULL, assigned_by BIGINT, status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE', PRIMARY KEY(user_id, role_id))");
    jdbc.execute("ALTER TABLE identity.user_roles ADD COLUMN IF NOT EXISTS assigned_by BIGINT");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS messaging.outbox (id UUID PRIMARY KEY, event_key VARCHAR(80) NOT NULL, template_key VARCHAR(80) NOT NULL, recipient_email VARCHAR(254) NOT NULL, payload JSONB NOT NULL, dedupe_key VARCHAR(180) NOT NULL UNIQUE, status VARCHAR(24) NOT NULL DEFAULT 'PENDING', attempts INTEGER NOT NULL DEFAULT 0, next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now())");
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS operational");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS operational.idempotency_records (id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, principal_key VARCHAR(160) NOT NULL, route_key VARCHAR(180) NOT NULL, idempotency_key UUID NOT NULL, request_sha256 CHAR(64) NOT NULL, status VARCHAR(16) NOT NULL CHECK (status IN ('PROCESSING','COMPLETED','FAILED')), http_status SMALLINT, response_body JSONB, resource_ref VARCHAR(160), created_at TIMESTAMPTZ NOT NULL DEFAULT now(), expires_at TIMESTAMPTZ NOT NULL, completed_at TIMESTAMPTZ, UNIQUE (principal_key, route_key, idempotency_key), CHECK (expires_at > created_at))");
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS audit");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS audit.user_activity_events (id BIGSERIAL PRIMARY KEY, event_code VARCHAR(80) NOT NULL, result VARCHAR(24) NOT NULL, resource_type VARCHAR(80), resource_id VARCHAR(180), metadata JSONB NOT NULL DEFAULT '{}'::jsonb)");
    jdbc.update("DELETE FROM messaging.outbox");
    jdbc.update("DELETE FROM identity.one_time_tokens");
    jdbc.update("DELETE FROM identity.access_requests");
    jdbc.update("DELETE FROM identity.user_roles");
    jdbc.update("DELETE FROM identity.roles");
    jdbc.update("DELETE FROM audit.user_activity_events");
    jdbc.update("DELETE FROM operational.idempotency_records");
  }

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void rejectsExpiredEmailVerificationAndTrackingTokens() throws Exception {
    UUID requestId = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status,submitted_at) VALUES(?,?,?,?,?,?,?,now()-interval '2 hours')",
        requestId,
        "NSS-EXPIRED",
        "expired@nss.test",
        "Expired",
        "Solicitação expirada",
        "USUARIO_COMUM",
        "AWAITING_EMAIL");
    insertExpiredToken("VERIFY_EMAIL", requestId.toString(), "expired-verification");
    insertExpiredToken("REQUEST_TRACKING", requestId.toString(), "expired-tracking");

    mockMvc
        .perform(
            post("/api/public/access-requests/verify")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"expired-verification\"}"))
        .andExpect(status().isGone());
    mockMvc
        .perform(
            get("/api/public/access-requests/status")
                .param("protocol", "NSS-EXPIRED")
                .param("secret", "expired-tracking"))
        .andExpect(status().isNotFound());
  }

  @Test
  void resendsVerificationRevokingOldTokenAndPersistingOnlyCiphertext() throws Exception {
    UUID requestId = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status) VALUES(?,?,?,?,?,?,?)",
        requestId,
        "NSS-RESEND",
        "recipient@nss.test",
        "Recipient",
        "Teste de reenvio",
        "USUARIO_COMUM",
        "AWAITING_EMAIL");
    jdbc.update(
        "INSERT INTO identity.one_time_tokens(id,purpose,subject_id,token_hash,email_normalized,expires_at) VALUES(?,?,?,?,?,now()+interval '1 hour')",
        UUID.randomUUID(),
        "VERIFY_EMAIL",
        requestId.toString(),
        sha256("old-verification-token"),
        "recipient@nss.test");

    mockMvc
        .perform(
            post("/api/public/access-requests/resend").param("protocol", "NSS-RESEND").with(csrf()))
        .andExpect(status().isAccepted());

    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM identity.one_time_tokens WHERE subject_id=? AND purpose='VERIFY_EMAIL' AND revoked_at IS NOT NULL",
            Integer.class,
            requestId.toString()));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM identity.one_time_tokens WHERE subject_id=? AND purpose='VERIFY_EMAIL' AND revoked_at IS NULL AND expires_at>now()",
            Integer.class,
            requestId.toString()));
    assertEquals(
        0,
        jdbc.queryForObject(
            "SELECT count(*) FROM identity.one_time_tokens WHERE subject_id=? AND purpose='VERIFY_EMAIL' AND revoked_at IS NULL AND token_hash=?",
            Integer.class,
            requestId.toString(),
            sha256("old-verification-token")));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM messaging.outbox WHERE template_key='access-request-verify' AND payload ? 'tokenCiphertext' AND NOT (payload ? 'token')",
            Integer.class));
    assertEquals(
        "AWAITING_EMAIL",
        jdbc.queryForObject(
            "SELECT status FROM identity.access_requests WHERE id=?", String.class, requestId));
    assertNotNull(
        jdbc.queryForObject(
            "SELECT payload->>'tokenCiphertext' FROM messaging.outbox WHERE template_key='access-request-verify'",
            String.class));
  }

  @Test
  void blocksNewRequestForSeventyTwoHoursAfterRejection() throws Exception {
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status,submitted_at,verified_at,decided_at) VALUES(?,?,?,?,?,?,?,?,now(),now()-interval '2 hours')",
        UUID.randomUUID(),
        "NSS-REJECTED",
        "blocked@nss.test",
        "Blocked",
        "Pedido recusado",
        "USUARIO_COMUM",
        "REJECTED",
        OffsetDateTime.now().minusHours(3));
    mockMvc
        .perform(
            post("/api/public/access-requests")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"Blocked\",\"email\":\"blocked@nss.test\",\"reason\":\"Novo pedido após recusa com documentação\",\"requestedPermissions\":[\"map.human.view\"],\"reviewConfirmed\":true,\"privacyNoticeAcknowledged\":true}"))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().string("Retry-After", org.hamcrest.Matchers.matchesPattern("[0-9]+")));
  }

  @Test
  void blocksFourthConfirmedRequestInThirtyDays() throws Exception {
    for (int i = 0; i < 3; i++) {
      jdbc.update(
          "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status,submitted_at,verified_at) VALUES(?,?,?,?,?,?,?,now()-interval '1 day',now()-interval '1 day')",
          UUID.randomUUID(),
          "NSS-CONFIRMED-" + i,
          "quota@nss.test",
          "Quota",
          "Pedido confirmado",
          "USUARIO_COMUM",
          "PENDING_REVIEW");
    }
    mockMvc
        .perform(
            post("/api/public/access-requests")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"Quota\",\"email\":\"quota@nss.test\",\"reason\":\"Quarto pedido confirmado para análise\",\"requestedPermissions\":[\"map.human.view\"],\"reviewConfirmed\":true,\"privacyNoticeAcknowledged\":true}"))
        .andExpect(status().isTooManyRequests());
  }

  @Test
  void persistsDecisionOutboxAuditAndReplaysOnlyTheSameDecisionKeyAndPayload() {
    UUID requestId = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status) VALUES(?,?,?,?,?,?,?)",
        requestId,
        "NSS-DECISION-" + requestId.toString().substring(0, 8),
        "decision@nss.test",
        "Decision",
        "Teste de decisão",
        "USUARIO_COMUM",
        "PENDING_REVIEW");
    String key = UUID.randomUUID().toString();
    var decision = new AccessDecisionRequest("REJECT", "Documentação incompleta", null);

    var status = decideAsAdmin(requestId, decision, key, "reviewer@nss.test");

    assertEquals("REJECTED", status.status());
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM messaging.outbox WHERE dedupe_key=?",
            Integer.class,
            "access-request:" + requestId + ":ACCESS_DENIED"));
    assertEquals(
        "COMPLETED",
        jdbc.queryForObject(
            "SELECT status FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=?",
            String.class,
            "reviewer@nss.test",
            "POST:/api/v1/access-requests/" + requestId + "/decision",
            UUID.fromString(key)));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM audit.user_activity_events WHERE resource_id=? AND event_code='ACCESS_REQUEST_DECISION'",
            Integer.class,
            requestId.toString()));
    assertEquals("REJECTED", decideAsAdmin(requestId, decision, key, "reviewer@nss.test").status());
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("reviewer@nss.test", "n/a", "ROLE_USUARIO_COMUM"));
    try {
      assertThrows(
          AccessDeniedException.class,
          () -> accessRequests.decide(requestId, decision, key, "test-step-up-proof"));
    } finally {
      SecurityContextHolder.clearContext();
    }
    assertThrows(
        IdempotencyConflictException.class,
        () ->
            decideAsAdmin(
                requestId,
                new AccessDecisionRequest("REJECT", "Different reason", null),
                key,
                "reviewer@nss.test"));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM audit.user_activity_events WHERE resource_id=? AND event_code='ACCESS_REQUEST_DECISION'",
            Integer.class,
            requestId.toString()));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM messaging.outbox WHERE dedupe_key=?",
            Integer.class,
            "access-request:" + requestId + ":ACCESS_DENIED"));
  }

  @Test
  void reclaimsAnIdempotencyKeyAfterItsTwentyFourHourRetentionExpires() {
    String principal = "reviewer@nss.test";
    String route = "POST:/api/v1/access-requests/expired/decision";
    UUID key = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,created_at,expires_at,http_status,completed_at) VALUES (?, ?, ?, repeat('a',64), 'COMPLETED', now()-interval '2 days', now()-interval '1 second', 200, now()-interval '1 day')",
        principal,
        route,
        key);

    assertTrue(repository.claimDecision(principal, route, key, "b".repeat(64)));
    assertEquals(
        "PROCESSING",
        jdbc.queryForObject(
            "SELECT status FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=?",
            String.class,
            principal,
            route,
            key));
    assertEquals(
        "b".repeat(64),
        jdbc.queryForObject(
            "SELECT request_sha256 FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=?",
            String.class,
            principal,
            route,
            key));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=? AND expires_at > now()+interval '23 hours' AND completed_at IS NULL",
            Integer.class,
            principal,
            route,
            key));
  }

  @Test
  void concurrentSameKeyDecisionReplaysOneAtomicResult() throws Exception {
    UUID requestId = UUID.randomUUID();
    String email = "concurrent-decision@nss.test";
    persist(email, "Concurrent reviewer", AccountType.ADMIN);
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status) VALUES(?,?,?,?,?,?,?)",
        requestId,
        "NSS-CONCURRENT-" + requestId.toString().substring(0, 8),
        "concurrent-applicant@nss.test",
        "Applicant",
        "Concurrent decision",
        "USUARIO_COMUM",
        "PENDING_REVIEW");
    String key = UUID.randomUUID().toString();
    var command = new AccessDecisionRequest("REJECT", "Duplicate request", null);
    var ready = new CountDownLatch(2);
    var start = new CountDownLatch(1);
    var pool = Executors.newFixedThreadPool(2);
    try {
      var first =
          pool.submit(
              () -> {
                ready.countDown();
                start.await();
                return decideAsAdmin(requestId, command, key, email);
              });
      var second =
          pool.submit(
              () -> {
                ready.countDown();
                start.await();
                return decideAsAdmin(requestId, command, key, email);
              });
      assertEquals(true, ready.await(5, TimeUnit.SECONDS));
      start.countDown();
      assertEquals("REJECTED", first.get(10, TimeUnit.SECONDS).status());
      assertEquals("REJECTED", second.get(10, TimeUnit.SECONDS).status());
    } finally {
      pool.shutdownNow();
    }
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM operational.idempotency_records WHERE route_key=? AND idempotency_key=? AND status='COMPLETED'",
            Integer.class,
            "POST:/api/v1/access-requests/" + requestId + "/decision",
            UUID.fromString(key)));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM audit.user_activity_events WHERE resource_id=? AND event_code='ACCESS_REQUEST_DECISION'",
            Integer.class,
            requestId.toString()));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM messaging.outbox WHERE dedupe_key=?",
            Integer.class,
            "access-request:" + requestId + ":ACCESS_DENIED"));
  }

  @Test
  void outboxFailureRollsBackDecisionAndIdempotencyClaim() {
    UUID requestId = UUID.randomUUID();
    String email = "rollback-decision@nss.test";
    persist(email, "Rollback reviewer", AccountType.ADMIN);
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status) VALUES(?,?,?,?,?,?,?)",
        requestId,
        "NSS-ROLLBACK-" + requestId.toString().substring(0, 8),
        "rollback-applicant@nss.test",
        "Applicant",
        "Rollback decision",
        "USUARIO_COMUM",
        "PENDING_REVIEW");
    String key = UUID.randomUUID().toString();
    org.mockito.Mockito.doThrow(new IllegalStateException("outbox unavailable"))
        .when(repository)
        .enqueueDecision(
            org.mockito.ArgumentMatchers.eq(requestId),
            org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.anyString());

    assertThrows(
        DataAccessException.class,
        () ->
            decideAsAdmin(
                requestId, new AccessDecisionRequest("REJECT", "Rollback", null), key, email));

    assertEquals(
        "PENDING_REVIEW",
        jdbc.queryForObject(
            "SELECT status FROM identity.access_requests WHERE id=?", String.class, requestId));
    assertEquals(
        0,
        jdbc.queryForObject(
            "SELECT count(*) FROM operational.idempotency_records WHERE route_key=? AND idempotency_key=?",
            Integer.class,
            "POST:/api/v1/access-requests/" + requestId + "/decision",
            UUID.fromString(key)));
    assertEquals(
        0,
        jdbc.queryForObject(
            "SELECT count(*) FROM audit.user_activity_events WHERE resource_id=? AND event_code='ACCESS_REQUEST_DECISION'",
            Integer.class,
            requestId.toString()));
    assertEquals(
        0,
        jdbc.queryForObject(
            "SELECT count(*) FROM messaging.outbox WHERE dedupe_key=?",
            Integer.class,
            "access-request:" + requestId + ":ACCESS_DENIED"));
  }

  @Test
  void approvalLinksTheExistingUserAndAssignsRequestedRoleAtomically() {
    User reviewer = persist("access-reviewer@nss.test", "Access Reviewer", AccountType.ADMIN);
    User applicant = persist("approved-applicant@nss.test", "Approved Applicant", AccountType.USER);
    jdbc.update("INSERT INTO identity.roles(code,name) VALUES ('USUARIO_COMUM','Usuário comum')");
    UUID requestId = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,requested_permissions,status,verified_at) VALUES(?,?,?,?,?,?,'{map.human.view}'::text[],?,now())",
        requestId,
        "NSS-APPROVE-" + requestId.toString().substring(0, 8),
        applicant.getEmail(),
        applicant.getNome(),
        "Acesso para consulta epidemiológica",
        "USUARIO_COMUM",
        "PENDING_REVIEW");
    String key = UUID.randomUUID().toString();

    var result =
        decideAsAdmin(
            requestId,
            new AccessDecisionRequest("APPROVE", "Aprovado", List.of("map.human.view")),
            key,
            reviewer.getEmail());

    assertEquals("APPROVED", result.status());
    assertEquals(
        applicant.getId(),
        jdbc.queryForObject(
            "SELECT user_id FROM identity.access_requests WHERE id=?", Long.class, requestId));
    assertEquals(
        reviewer.getId(),
        jdbc.queryForObject(
            "SELECT ur.assigned_by FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND r.code='USUARIO_COMUM' AND ur.status='ACTIVE'",
            Long.class,
            applicant.getId()));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM messaging.outbox WHERE dedupe_key=?",
            Integer.class,
            "access-request:" + requestId + ":ACCESS_APPROVED"));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM audit.user_activity_events WHERE resource_id=? AND event_code='ACCESS_REQUEST_DECISION' AND metadata->>'decision'='APPROVE'",
            Integer.class,
            requestId.toString()));
    assertEquals(
        "COMPLETED",
        jdbc.queryForObject(
            "SELECT status FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=?",
            String.class,
            reviewer.getEmail(),
            "POST:/api/v1/access-requests/" + requestId + "/decision",
            UUID.fromString(key)));
  }

  @Test
  void approvalCannotGrantUnrequestedPermissions() {
    String reviewerEmail = "non-chief-admin@nss.test";
    persist(reviewerEmail, "Non-chief admin", AccountType.ADMIN);
    UUID explicitRequest = UUID.randomUUID();
    UUID desiredRequest = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status) VALUES(?,?,?,?,?,?,?)",
        explicitRequest,
        "NSS-EXPLICIT-" + explicitRequest.toString().substring(0, 8),
        "explicit@nss.test",
        "Explicit",
        "Explicit privileged role",
        "USUARIO_COMUM",
        "PENDING_REVIEW");
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status) VALUES(?,?,?,?,?,?,?)",
        desiredRequest,
        "NSS-DESIRED-" + desiredRequest.toString().substring(0, 8),
        "desired@nss.test",
        "Desired",
        "Desired privileged role",
        "ADMINISTRADOR",
        "PENDING_REVIEW");
    String explicitKey = UUID.randomUUID().toString();
    String desiredKey = UUID.randomUUID().toString();

    assertThrows(
        IllegalArgumentException.class,
        () ->
            decideAsAdmin(
                explicitRequest,
                new AccessDecisionRequest("APPROVE", "approved", List.of("map.animal.view")),
                explicitKey,
                reviewerEmail));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            decideAsAdmin(
                desiredRequest,
                new AccessDecisionRequest("APPROVE", "approved", List.of("map.animal.view")),
                desiredKey,
                reviewerEmail));

    for (UUID requestId : List.of(explicitRequest, desiredRequest)) {
      assertEquals(
          "PENDING_REVIEW",
          jdbc.queryForObject(
              "SELECT status FROM identity.access_requests WHERE id=?", String.class, requestId));
      assertEquals(
          0,
          jdbc.queryForObject(
              "SELECT count(*) FROM identity.access_requests WHERE id=? AND user_id IS NOT NULL",
              Integer.class,
              requestId));
      assertEquals(
          0,
          jdbc.queryForObject(
              "SELECT count(*) FROM operational.idempotency_records WHERE route_key LIKE ?",
              Integer.class,
              "%" + requestId + "%"));
      assertEquals(
          0,
          jdbc.queryForObject(
              "SELECT count(*) FROM messaging.outbox WHERE dedupe_key LIKE ?",
              Integer.class,
              "access-request:" + requestId + ":%"));
      assertEquals(
          0,
          jdbc.queryForObject(
              "SELECT count(*) FROM audit.user_activity_events WHERE resource_id=?",
              Integer.class,
              requestId.toString()));
    }
  }

  private User persist(String email, String name, AccountType accountType) {
    User user = new User();
    user.setEmail(email);
    user.setNome(name);
    user.setAccountType(accountType);
    user.setAtivo(true);
    return users.saveAndFlush(user);
  }

  private AccessRequestStatusResponse decideAsAdmin(
      UUID requestId, AccessDecisionRequest command, String key, String email) {
    if (users.findByEmailIgnoreCase(email).isEmpty())
      persist(email, "Access reviewer", AccountType.ADMIN);
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken(email, "n/a", "ROLE_ADMINISTRADOR"));
    try {
      return accessRequests.decide(requestId, command, key, "test-step-up-proof");
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private void insertExpiredToken(String purpose, String subject, String rawToken) {
    jdbc.update(
        "INSERT INTO identity.one_time_tokens(id,purpose,subject_id,token_hash,email_normalized,created_at,expires_at) VALUES(?,?,?,?,?,? ,?)",
        UUID.randomUUID(),
        purpose,
        subject,
        sha256(rawToken),
        "expired@nss.test",
        OffsetDateTime.now().minusHours(2),
        OffsetDateTime.now().minusHours(1));
  }

  private String sha256(String value) {
    try {
      return java.util.HexFormat.of()
          .formatHex(
              java.security.MessageDigest.getInstance("SHA-256")
                  .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (java.security.GeneralSecurityException exception) {
      throw new AssertionError(exception);
    }
  }
}
