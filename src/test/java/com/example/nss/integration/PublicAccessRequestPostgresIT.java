package com.example.nss.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import com.example.nss.user.service.AuthRateLimiter;
import com.example.nss.user.service.AccessRequestService;
import com.example.nss.user.entity.AccessRequestCommand;
import com.example.nss.shared.service.MailService;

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
    var submission = accessRequests.submit(new AccessRequestCommand(
        "Ana Silva", "ana@nss.test", "Consulta epidemiológica", "USUARIO_COMUM"));
    String ciphertext = jdbc.queryForObject(
        "SELECT payload->>'tokenCiphertext' FROM messaging.outbox WHERE template_key='access-request-verify'",
        String.class);
    String rawToken = com.example.nss.shared.service.OutboxPayloadCrypto.decrypt(
        TEST_OUTBOX_SECRET, ciphertext);
    String hash = jdbc.queryForObject(
        "SELECT token_hash FROM identity.one_time_tokens WHERE purpose='VERIFY_EMAIL'",
        String.class).trim();
    org.junit.jupiter.api.Assertions.assertEquals(43, rawToken.length());
    org.junit.jupiter.api.Assertions.assertEquals(32,
        java.util.Base64.getUrlDecoder().decode(rawToken).length);
    org.junit.jupiter.api.Assertions.assertEquals(sha256(rawToken), hash);
    org.junit.jupiter.api.Assertions.assertFalse(ciphertext.contains(rawToken));
    org.junit.jupiter.api.Assertions.assertEquals(43, submission.trackingSecret().length());
  }

  @BeforeEach
  void schema() {
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS identity");
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS messaging");
    jdbc.execute("CREATE TABLE IF NOT EXISTS identity.access_requests (id UUID PRIMARY KEY, request_code VARCHAR(32) NOT NULL UNIQUE, email_normalized VARCHAR(254) NOT NULL, applicant_name VARCHAR(150) NOT NULL, justification TEXT NOT NULL, desired_role VARCHAR(40), status VARCHAR(24) NOT NULL, submitted_at TIMESTAMPTZ NOT NULL DEFAULT now(), verified_at TIMESTAMPTZ, decided_at TIMESTAMPTZ, version BIGINT NOT NULL DEFAULT 0)");
    jdbc.execute("CREATE TABLE IF NOT EXISTS identity.one_time_tokens (id UUID PRIMARY KEY, purpose VARCHAR(40) NOT NULL, subject_id VARCHAR(80) NOT NULL, token_hash CHAR(64) NOT NULL UNIQUE, email_normalized VARCHAR(254), created_at TIMESTAMPTZ NOT NULL DEFAULT now(), expires_at TIMESTAMPTZ NOT NULL, consumed_at TIMESTAMPTZ, revoked_at TIMESTAMPTZ)");
    jdbc.execute("CREATE TABLE IF NOT EXISTS messaging.outbox (id UUID PRIMARY KEY, event_key VARCHAR(80) NOT NULL, template_key VARCHAR(80) NOT NULL, recipient_email VARCHAR(254) NOT NULL, payload JSONB NOT NULL, dedupe_key VARCHAR(180) NOT NULL UNIQUE, status VARCHAR(24) NOT NULL DEFAULT 'PENDING', attempts INTEGER NOT NULL DEFAULT 0, next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now())");
    jdbc.update("DELETE FROM messaging.outbox");
    jdbc.update("DELETE FROM identity.one_time_tokens");
    jdbc.update("DELETE FROM identity.access_requests");
  }

  @Test
  void rejectsExpiredEmailVerificationAndTrackingTokens() throws Exception {
    UUID requestId = UUID.randomUUID();
    jdbc.update("INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status,submitted_at) VALUES(?,?,?,?,?,?,?,now()-interval '2 hours')",
        requestId, "NSS-EXPIRED", "expired@nss.test", "Expired", "Solicitação expirada", "USUARIO_COMUM", "AWAITING_EMAIL");
    insertExpiredToken("VERIFY_EMAIL", requestId.toString(), "expired-verification");
    insertExpiredToken("REQUEST_TRACKING", requestId.toString(), "expired-tracking");

    mockMvc.perform(post("/api/public/access-requests/verify")
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"token\":\"expired-verification\"}"))
        .andExpect(status().isGone());
    mockMvc.perform(get("/api/public/access-requests/status")
            .param("protocol", "NSS-EXPIRED")
            .param("secret", "expired-tracking"))
        .andExpect(status().isNotFound());
  }

  @Test
  void resendsVerificationRevokingOldTokenAndPersistingOnlyCiphertext() throws Exception {
    UUID requestId = UUID.randomUUID();
    jdbc.update("INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status) VALUES(?,?,?,?,?,?,?)",
        requestId, "NSS-RESEND", "recipient@nss.test", "Recipient", "Teste de reenvio", "USUARIO_COMUM", "AWAITING_EMAIL");
    jdbc.update("INSERT INTO identity.one_time_tokens(id,purpose,subject_id,token_hash,email_normalized,expires_at) VALUES(?,?,?,?,?,now()+interval '1 hour')",
        UUID.randomUUID(), "VERIFY_EMAIL", requestId.toString(), sha256("old-verification-token"), "recipient@nss.test");

    mockMvc.perform(post("/api/public/access-requests/resend")
            .param("protocol", "NSS-RESEND")
            .with(csrf()))
        .andExpect(status().isAccepted());

    assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identity.one_time_tokens WHERE subject_id=? AND purpose='VERIFY_EMAIL' AND revoked_at IS NOT NULL", Integer.class, requestId.toString()));
    assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identity.one_time_tokens WHERE subject_id=? AND purpose='VERIFY_EMAIL' AND revoked_at IS NULL AND expires_at>now()", Integer.class, requestId.toString()));
    assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM identity.one_time_tokens WHERE subject_id=? AND purpose='VERIFY_EMAIL' AND revoked_at IS NULL AND token_hash=?", Integer.class, requestId.toString(), sha256("old-verification-token")));
    assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM messaging.outbox WHERE template_key='access-request-verify' AND payload ? 'tokenCiphertext' AND NOT (payload ? 'token')", Integer.class));
    assertEquals("AWAITING_EMAIL", jdbc.queryForObject("SELECT status FROM identity.access_requests WHERE id=?", String.class, requestId));
    assertNotNull(jdbc.queryForObject("SELECT payload->>'tokenCiphertext' FROM messaging.outbox WHERE template_key='access-request-verify'", String.class));
  }

  @Test
  void blocksNewRequestForSeventyTwoHoursAfterRejection() throws Exception {
    jdbc.update("INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status,submitted_at,verified_at,decided_at) VALUES(?,?,?,?,?,?,?,?,now(),now()-interval '2 hours')",
        UUID.randomUUID(), "NSS-REJECTED", "blocked@nss.test", "Blocked", "Pedido recusado", "USUARIO_COMUM", "REJECTED", OffsetDateTime.now().minusHours(3));
    mockMvc.perform(post("/api/public/access-requests")
            .with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Blocked\",\"email\":\"blocked@nss.test\",\"reason\":\"Novo pedido após recusa\",\"requestedRole\":\"USUARIO_COMUM\",\"reviewConfirmed\":true,\"privacyNoticeAcknowledged\":true}"))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().string("Retry-After", org.hamcrest.Matchers.matchesPattern("[0-9]+")));
  }

  @Test
  void blocksFourthConfirmedRequestInThirtyDays() throws Exception {
    for (int i = 0; i < 3; i++) {
      jdbc.update("INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,desired_role,status,submitted_at,verified_at) VALUES(?,?,?,?,?,?,?,now()-interval '1 day',now()-interval '1 day')",
          UUID.randomUUID(), "NSS-CONFIRMED-" + i, "quota@nss.test", "Quota", "Pedido confirmado", "USUARIO_COMUM", "PENDING_REVIEW");
    }
    mockMvc.perform(post("/api/public/access-requests")
            .with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Quota\",\"email\":\"quota@nss.test\",\"reason\":\"Quarto pedido confirmado\",\"requestedRole\":\"USUARIO_COMUM\",\"reviewConfirmed\":true,\"privacyNoticeAcknowledged\":true}"))
        .andExpect(status().isTooManyRequests());
  }

  private void insertExpiredToken(String purpose, String subject, String rawToken) {
    jdbc.update("INSERT INTO identity.one_time_tokens(id,purpose,subject_id,token_hash,email_normalized,created_at,expires_at) VALUES(?,?,?,?,?,? ,?)",
        UUID.randomUUID(), purpose, subject, sha256(rawToken), "expired@nss.test",
        OffsetDateTime.now().minusHours(2), OffsetDateTime.now().minusHours(1));
  }

  private String sha256(String value) {
    try {
      return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (java.security.GeneralSecurityException exception) {
      throw new AssertionError(exception);
    }
  }
}
