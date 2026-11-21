package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest
class OutboxWorkerPostgresIT {
  private static final String SECRET = "outbox-integration-secret";

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("nss-schema/app.sql");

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
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS messaging");
    jdbc.execute("CREATE TABLE IF NOT EXISTS messaging.outbox (id UUID PRIMARY KEY, event_key VARCHAR(80) NOT NULL, template_key VARCHAR(80) NOT NULL, recipient_email VARCHAR(254) NOT NULL, payload JSONB NOT NULL, dedupe_key VARCHAR(180) NOT NULL UNIQUE, status VARCHAR(24) NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(), last_error_class VARCHAR(80), created_at TIMESTAMPTZ DEFAULT now(), sent_at TIMESTAMPTZ)");
    jdbc.update("DELETE FROM messaging.outbox");
    org.mockito.Mockito.reset(mail);
    worker = new OutboxWorker(jdbc, mail, new ObjectMapper());
    ReflectionTestUtils.setField(worker, "outboxPayloadSecret", SECRET);
  }

  @Test
  void sendsOnceAndDoesNotSelectAlreadySentMessageAgain() {
    UUID id = insert(0);

    worker.deliver();
    worker.deliver();

    assertEquals("SENT", state(id));
    assertEquals(1, attempts(id));
    verify(mail).sendTemplate(eq("recipient@nss.test"), eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.VERIFY_EMAIL), any());
    verifyNoMoreInteractions(mail);
  }

  @Test
  void movesToPermanentFailureAfterSixthAttempt() {
    UUID id = insert(5);
    doThrow(new RuntimeException("smtp 550")).when(mail).sendTemplate(
        eq("recipient@nss.test"), eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.VERIFY_EMAIL), any());

    worker.deliver();

    assertEquals("FAILED_PERMANENT", state(id));
    assertEquals(6, attempts(id));
    assertEquals("RuntimeException", jdbc.queryForObject("SELECT last_error_class FROM messaging.outbox WHERE id=?", String.class, id));
  }

  private UUID insert(int attempts) {
    UUID id = UUID.randomUUID();
    String ciphertext = OutboxPayloadCrypto.encrypt(SECRET, "token-it");
    jdbc.update("INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key,status,attempts,next_attempt_at) VALUES (?, 'ACCESS', 'VERIFY', 'recipient@nss.test', (?::jsonb), ?, 'PENDING', ?, now())",
        id, "{\"requestId\":\"" + id + "\",\"tokenCiphertext\":\"" + ciphertext + "\"}", id.toString(), attempts);
    return id;
  }

  private String state(UUID id) { return jdbc.queryForObject("SELECT status FROM messaging.outbox WHERE id=?", String.class, id); }
  private int attempts(UUID id) { return jdbc.queryForObject("SELECT attempts FROM messaging.outbox WHERE id=?", Integer.class, id); }
}
