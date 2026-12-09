package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.example.nss.shared.exception.MailDeliveryException;
import com.example.nss.shared.repository.OutboxRepository;
import com.example.nss.shared.service.MailService;
import com.example.nss.shared.service.OutboxPayloadCrypto;
import com.example.nss.shared.service.OutboxWorker;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest
@ActiveProfiles("test")
class OutboxWorkerPostgresIT {
  private static final String SECRET = "outbox-integration-secret";

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("fixtures/nss-schema/app.sql");

  @Autowired JdbcTemplate jdbc;
  @MockitoBean MailService mail;
  OutboxWorker worker;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("analytics.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("analytics.datasource.username", POSTGRES::getUsername);
    registry.add("analytics.datasource.password", POSTGRES::getPassword);
    registry.add("nss.outbox.enabled", () -> "false");
    registry.add("spring.docker.compose.enabled", () -> false);
  }

  @BeforeEach
  void schema() {
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS identity");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS identity.access_requests (id UUID PRIMARY KEY, request_code VARCHAR(32) NOT NULL UNIQUE, email_normalized VARCHAR(254) NOT NULL, applicant_name VARCHAR(150) NOT NULL, justification TEXT NOT NULL, status VARCHAR(24) NOT NULL)");
    jdbc.update("DELETE FROM identity.access_requests");
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS messaging");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS messaging.outbox (id UUID PRIMARY KEY, event_key VARCHAR(80) NOT NULL, template_key VARCHAR(80) NOT NULL, recipient_email VARCHAR(254) NOT NULL, payload JSONB NOT NULL, dedupe_key VARCHAR(180) NOT NULL UNIQUE, status VARCHAR(24) NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(), last_error_class VARCHAR(80), created_at TIMESTAMPTZ DEFAULT now(), sent_at TIMESTAMPTZ)");
    jdbc.update("DELETE FROM messaging.outbox");
    org.mockito.Mockito.reset(mail);
    worker = new OutboxWorker(new OutboxRepository(jdbc), mail, new ObjectMapper());
    ReflectionTestUtils.setField(worker, "outboxPayloadSecret", SECRET);
    ReflectionTestUtils.setField(worker, "frontendUrl", "https://localhost:8443");
  }

  @Test
  void sendsOnceAndDoesNotSelectAlreadySentMessageAgain() {
    UUID id = insert(0);

    worker.deliver();
    worker.deliver();

    assertEquals("SENT", state(id));
    assertEquals(1, attempts(id));
    String protocol =
        "NSS-" + id.toString().replace("-", "").substring(0, 12).toUpperCase(java.util.Locale.ROOT);
    verify(mail)
        .sendTemplate(
            eq("recipient@nss.test"),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.VERIFY_EMAIL),
            argThat(
                values ->
                    "https://localhost:8443/confirmar-acesso?token=token-it"
                            .equals(values.get("actionUrl"))
                        && protocol.equals(values.get("protocol"))));
    verifyNoMoreInteractions(mail);
  }

  @Test
  void keepsTransientFailurePendingForALaterAttempt() {
    UUID id = insert(0);
    doThrow(new RuntimeException("smtp temporarily unavailable"))
        .when(mail)
        .sendTemplate(
            eq("recipient@nss.test"),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.VERIFY_EMAIL),
            any());

    worker.deliver();

    assertEquals("PENDING", state(id));
    assertEquals(1, attempts(id));
    assertEquals(
        "RuntimeException",
        jdbc.queryForObject(
            "SELECT last_error_class FROM messaging.outbox WHERE id=?", String.class, id));
    assertEquals(
        true,
        jdbc.queryForObject(
            "SELECT jsonb_exists(payload, 'tokenCiphertext') FROM messaging.outbox WHERE id=?",
            Boolean.class,
            id));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM messaging.outbox WHERE id=? AND next_attempt_at > now()",
            Integer.class,
            id));

    jdbc.update("UPDATE messaging.outbox SET next_attempt_at=now() WHERE id=?", id);
    org.mockito.Mockito.reset(mail);
    worker.deliver();

    assertEquals("SENT", state(id));
    assertEquals(2, attempts(id));
    assertEquals(
        false,
        jdbc.queryForObject(
            "SELECT jsonb_exists(payload, 'tokenCiphertext') FROM messaging.outbox WHERE id=?",
            Boolean.class,
            id));
  }

  @Test
  void movesToPermanentFailureAfterSixthAttempt() {
    UUID id = insert(5);
    doThrow(new RuntimeException("smtp 550"))
        .when(mail)
        .sendTemplate(
            eq("recipient@nss.test"),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.VERIFY_EMAIL),
            any());

    worker.deliver();

    assertEquals("FAILED_PERMANENT", state(id));
    assertEquals(6, attempts(id));
    assertEquals(
        "RuntimeException",
        jdbc.queryForObject(
            "SELECT last_error_class FROM messaging.outbox WHERE id=?", String.class, id));
    assertEquals(
        false,
        jdbc.queryForObject(
            "SELECT jsonb_exists(payload, 'tokenCiphertext') FROM messaging.outbox WHERE id=?",
            Boolean.class,
            id));
  }

  @Test
  void movesPermanentSmtpFailureToDlqWithoutRetrying() {
    UUID id = insert(0);
    doThrow(new MailDeliveryException(new RuntimeException("SMTP 550 5.1.1 recipient rejected")))
        .when(mail)
        .sendTemplate(
            eq("recipient@nss.test"),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.VERIFY_EMAIL),
            any());

    worker.deliver();

    assertEquals("FAILED_PERMANENT", state(id));
    assertEquals(1, attempts(id));
    assertEquals(
        false,
        jdbc.queryForObject(
            "SELECT jsonb_exists(payload, 'tokenCiphertext') FROM messaging.outbox WHERE id=?",
            Boolean.class,
            id));
    assertEquals(
        0,
        jdbc.queryForObject(
            "SELECT count(*) FROM messaging.outbox WHERE id=? AND status='PENDING'",
            Integer.class,
            id));
  }

  @Test
  void keepsTransientSmtpFailurePending() {
    UUID id = insert(0);
    doThrow(new MailDeliveryException(new RuntimeException("SMTP 450 4.2.0 temporary failure")))
        .when(mail)
        .sendTemplate(
            eq("recipient@nss.test"),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.VERIFY_EMAIL),
            any());

    worker.deliver();

    assertEquals("PENDING", state(id));
    assertEquals(1, attempts(id));
  }

  @Test
  void removesClinicInvitationCiphertextAfterPermanentFailure() {
    UUID id = UUID.randomUUID();
    String ciphertext = OutboxPayloadCrypto.encrypt(SECRET, "clinic-token-it");
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key,status,attempts,next_attempt_at) VALUES (?, 'CLINIC_INVITATION', 'INVITATION', 'representative@nss.test', jsonb_build_object('tokenCiphertext', ?, 'values', jsonb_build_object('organization', 'Clínica de teste')), ?, 'PENDING', 5, now())",
        id,
        ciphertext,
        id.toString());
    doThrow(new RuntimeException("smtp 550"))
        .when(mail)
        .sendTemplate(
            eq("representative@nss.test"),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.INVITATION),
            any());

    worker.deliver();

    assertEquals("FAILED_PERMANENT", state(id));
    assertEquals(
        false,
        jdbc.queryForObject(
            "SELECT jsonb_exists(payload, 'tokenCiphertext') FROM messaging.outbox WHERE id=?",
            Boolean.class,
            id));
    verify(mail)
        .sendTemplate(
            eq("representative@nss.test"),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.INVITATION),
            any());
    verifyNoMoreInteractions(mail);
  }

  @Test
  void sendsClinicInvitationWithHttpsFragmentAndDecryptsOnlyForDelivery() {
    UUID id = UUID.randomUUID();
    String ciphertext = OutboxPayloadCrypto.encrypt(SECRET, "clinic-token-it");
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key,status,attempts,next_attempt_at) VALUES (?, 'CLINIC_INVITATION', 'INVITATION', 'representative@nss.test', jsonb_build_object('tokenCiphertext', ?, 'values', jsonb_build_object('organization', 'Clínica de teste', 'invitationType', 'representante de clínica veterinária')), ?, 'PENDING', 0, now())",
        id,
        ciphertext,
        id.toString());

    worker.deliver();

    assertEquals("SENT", state(id));
    assertEquals(1, attempts(id));
    String storedPayload =
        jdbc.queryForObject(
            "SELECT payload::text FROM messaging.outbox WHERE id=?", String.class, id);
    org.junit.jupiter.api.Assertions.assertFalse(storedPayload.contains("clinic-token-it"));
    assertEquals(
        false,
        jdbc.queryForObject(
            "SELECT jsonb_exists(payload, 'tokenCiphertext') FROM messaging.outbox WHERE id=?",
            Boolean.class,
            id));
    verify(mail)
        .sendTemplate(
            eq("representative@nss.test"),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.INVITATION),
            argThat(
                values ->
                    "https://localhost:8443/aceitar-convite#token=clinic-token-it"
                            .equals(values.get("actionUrl"))
                        && "Clínica de teste".equals(values.get("organization"))));
    verifyNoMoreInteractions(mail);
  }

  private UUID insert(int attempts) {
    UUID id = UUID.randomUUID();
    String protocol =
        "NSS-" + id.toString().replace("-", "").substring(0, 12).toUpperCase(java.util.Locale.ROOT);
    jdbc.update(
        "INSERT INTO identity.access_requests(id,request_code,email_normalized,applicant_name,justification,status) VALUES(?,?,?,?,?,?)",
        id,
        protocol,
        "recipient@nss.test",
        "Recipient",
        "Solicitação para teste de verificação",
        "AWAITING_EMAIL");
    String ciphertext = OutboxPayloadCrypto.encrypt(SECRET, "token-it");
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key,status,attempts,next_attempt_at) VALUES (?, 'ACCESS', 'VERIFY', 'recipient@nss.test', (?::jsonb), ?, 'PENDING', ?, now())",
        id,
        "{\"requestId\":\"" + id + "\",\"tokenCiphertext\":\"" + ciphertext + "\"}",
        id.toString(),
        attempts);
    return id;
  }

  private String state(UUID id) {
    return jdbc.queryForObject("SELECT status FROM messaging.outbox WHERE id=?", String.class, id);
  }

  private int attempts(UUID id) {
    return jdbc.queryForObject(
        "SELECT attempts FROM messaging.outbox WHERE id=?", Integer.class, id);
  }
}
