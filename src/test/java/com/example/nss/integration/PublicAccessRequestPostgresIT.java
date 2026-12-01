package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.shared.service.MailService;
import com.example.nss.user.entity.AccessDecisionCommand;
import com.example.nss.user.entity.AccessRequestCommand;
import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.UserRepository;
import com.example.nss.user.service.AccessRequestService;
import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("nss-schema/app.sql");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbc;
  @Autowired AccessRequestService accessRequests;
  @Autowired UserRepository users;
  @MockitoBean AuthRateLimiter rateLimiter;
  @MockitoBean MailService mailService;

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
            new AccessRequestCommand(
                "Ana Silva", "ana@nss.test", "Consulta epidemiológica", "USUARIO_COMUM"));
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

  @BeforeEach
  void schema() {
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS identity");
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS messaging");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS identity.access_requests (id UUID PRIMARY KEY, request_code VARCHAR(32) NOT NULL UNIQUE, email_normalized VARCHAR(254) NOT NULL, applicant_name VARCHAR(150) NOT NULL, justification TEXT NOT NULL, desired_role VARCHAR(40), status VARCHAR(24) NOT NULL, submitted_at TIMESTAMPTZ NOT NULL DEFAULT now(), verified_at TIMESTAMPTZ, decided_at TIMESTAMPTZ, public_decision VARCHAR(24), internal_reason TEXT, user_id BIGINT, version BIGINT NOT NULL DEFAULT 0)");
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
        "CREATE TABLE IF NOT EXISTS operational.idempotency_records (principal_key VARCHAR(254) NOT NULL, route_key VARCHAR(240) NOT NULL, idempotency_key UUID NOT NULL, request_sha256 CHAR(64) NOT NULL, status VARCHAR(24) NOT NULL, expires_at TIMESTAMPTZ NOT NULL, http_status INTEGER, completed_at TIMESTAMPTZ, PRIMARY KEY (principal_key, route_key, idempotency_key))");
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
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"Blocked\",\"email\":\"blocked@nss.test\",\"reason\":\"Novo pedido após recusa\",\"requestedRole\":\"USUARIO_COMUM\",\"reviewConfirmed\":true,\"privacyNoticeAcknowledged\":true}"))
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
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"Quota\",\"email\":\"quota@nss.test\",\"reason\":\"Quarto pedido confirmado\",\"requestedRole\":\"USUARIO_COMUM\",\"reviewConfirmed\":true,\"privacyNoticeAcknowledged\":true}"))
        .andExpect(status().isTooManyRequests());
  }

  @Test
  void persistsDecisionOutboxAuditAndRejectsReplayedDecisionKey() {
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
    var decision = new AccessDecisionCommand("REJECT", "Documentação incompleta", null);

    var status = accessRequests.decide(requestId, decision, key, "reviewer@nss.test");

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
    assertThrows(
        DataIntegrityViolationException.class,
        () -> accessRequests.decide(requestId, decision, key, "reviewer@nss.test"));
  }

  @Test
  void approvalLinksTheExistingUserAndAssignsRequestedRoleAtomically() {
    User reviewer = persist("access-reviewer@nss.test", "Access Reviewer", AccountType.ADMIN);
    User applicant = persist("approved-applicant@nss.test", "Approved Applicant", AccountType.USER);
    jdbc.update("INSERT INTO identity.roles(code,name) VALUES ('USUARIO_COMUM','Usuário comum')");
    UUID requestId = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status,verified_at) VALUES(?,?,?,?,?,?,?,now())",
        requestId,
        "NSS-APPROVE-" + requestId.toString().substring(0, 8),
        applicant.getEmail(),
        applicant.getNome(),
        "Acesso para consulta epidemiológica",
        "USUARIO_COMUM",
        "PENDING_REVIEW");
    String key = UUID.randomUUID().toString();

    var result =
        accessRequests.decide(
            requestId,
            new AccessDecisionCommand("APPROVE", "Aprovado", List.of("USUARIO_COMUM")),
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

  private User persist(String email, String name, AccountType accountType) {
    User user = new User();
    user.setEmail(email);
    user.setNome(name);
    user.setAccountType(accountType);
    user.setAtivo(true);
    return users.saveAndFlush(user);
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
