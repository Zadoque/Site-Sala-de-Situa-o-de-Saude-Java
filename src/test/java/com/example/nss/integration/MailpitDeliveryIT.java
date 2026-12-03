package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.shared.repository.EmailTemplateRepository;
import com.example.nss.shared.repository.OutboxRepository;
import com.example.nss.shared.repository.OutboxRepository.OutboxMessage;
import com.example.nss.shared.service.EmailTemplateRenderer;
import com.example.nss.shared.service.MailService;
import com.example.nss.shared.service.OutboxPayloadCrypto;
import com.example.nss.shared.service.OutboxWorker;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.GenericContainer;

class MailpitDeliveryIT {
  private static final String FRONTEND_URL = "https://nss.test.invalid";
  private static final String PAYLOAD_SECRET = "isolated-mailpit-test-secret";
  private static final GenericContainer<?> MAILPIT =
      new GenericContainer<>("axllent/mailpit:v1.27").withExposedPorts(1025, 8025);
  private static boolean startedHere;
  private static String host;
  private static int smtpPort;
  private static int apiPort;

  @BeforeAll
  static void configureMailpit() {
    host = System.getenv("NSS_MAILPIT_HOST");
    if (host == null || host.isBlank()) {
      MAILPIT.start();
      startedHere = true;
      host = MAILPIT.getHost();
      smtpPort = MAILPIT.getMappedPort(1025);
      apiPort = MAILPIT.getMappedPort(8025);
    } else {
      smtpPort = Integer.parseInt(System.getenv().getOrDefault("NSS_MAILPIT_SMTP_PORT", "1025"));
      apiPort = Integer.parseInt(System.getenv().getOrDefault("NSS_MAILPIT_API_PORT", "8025"));
    }
  }

  @AfterAll
  static void stopMailpitStartedByThisTest() {
    if (startedHere) MAILPIT.stop();
  }

  @Test
  void processesOutboxTemplatesAndDeliversConfiguredLinksThroughMailpit() throws Exception {
    var repository = mock(OutboxRepository.class);
    var templates = mock(EmailTemplateRepository.class);
    when(templates.findActive(org.mockito.ArgumentMatchers.anyString())).thenReturn(List.of());
    var renderer = new EmailTemplateRenderer(templates);
    ReflectionTestUtils.setField(renderer, "frontendUrl", FRONTEND_URL);
    ReflectionTestUtils.setField(renderer, "firstAccessFrontendUrl", FRONTEND_URL);

    UUID verificationRequestId = UUID.randomUUID();
    UUID verificationMailId = UUID.randomUUID();
    UUID clinicInvitationMailId = UUID.randomUUID();
    String verificationToken = "verification-token-once";
    String clinicToken = "clinic-invitation-token-once";
    when(repository.claimDue())
        .thenReturn(
            List.of(
                new OutboxMessage(
                    verificationMailId,
                    "ACCESS_REQUEST_VERIFICATION",
                    "applicant@nss.test",
                    new ObjectMapper()
                        .writeValueAsString(
                            Map.of(
                                "requestId", verificationRequestId.toString(),
                                "tokenCiphertext",
                                    OutboxPayloadCrypto.encrypt(PAYLOAD_SECRET, verificationToken),
                                "values", Map.of("name", "Applicant"))),
                    "VERIFY_EMAIL",
                    0),
                new OutboxMessage(
                    clinicInvitationMailId,
                    "CLINIC_INVITATION",
                    "representative@nss.test",
                    new ObjectMapper()
                        .writeValueAsString(
                            Map.of(
                                "tokenCiphertext",
                                    OutboxPayloadCrypto.encrypt(PAYLOAD_SECRET, clinicToken),
                                "values",
                                    Map.of(
                                        "organization", "Clínica de teste",
                                        "invitationType", "representante de clínica"))),
                    "INVITATION",
                    0)));
    when(repository.accessRequestCode(verificationRequestId)).thenReturn("NSS-123456789ABC");

    JavaMailSenderImpl sender = new JavaMailSenderImpl();
    sender.setHost(host);
    sender.setPort(smtpPort);
    var worker =
        new OutboxWorker(repository, new MailService(sender, renderer), new ObjectMapper());
    ReflectionTestUtils.setField(worker, "outboxPayloadSecret", PAYLOAD_SECRET);
    ReflectionTestUtils.setField(worker, "frontendUrl", FRONTEND_URL);
    worker.deliver();

    verify(repository).markSent(verificationMailId);
    verify(repository).markSent(clinicInvitationMailId);
    HttpRequest request =
        HttpRequest.newBuilder()
            .uri(URI.create("http://" + host + ":" + apiPort + "/api/v1/messages"))
            .GET()
            .build();
    HttpResponse<String> response =
        HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertTrue(response.statusCode() == 200);
    assertTrue(response.body().contains("Confirmação de e-mail da solicitação NSS"));
    var messages = new ObjectMapper().readTree(response.body()).path("messages");
    String verificationMessageId = null;
    String clinicMessageId = null;
    for (var message : messages) {
      String recipient = message.path("To").path(0).path("Address").asText();
      if (recipient.equals("applicant@nss.test"))
        verificationMessageId = message.path("ID").asText();
      if (recipient.equals("representative@nss.test"))
        clinicMessageId = message.path("ID").asText();
    }
    assertNotNull(verificationMessageId);
    assertNotNull(clinicMessageId);
    String verificationText = messageText(verificationMessageId);
    String clinicText = messageText(clinicMessageId);
    assertTrue(
        verificationText.contains(FRONTEND_URL + "/confirmar-acesso?token=" + verificationToken));
    assertTrue(verificationText.contains("NSS-123456789ABC"));
    assertTrue(clinicText.contains(FRONTEND_URL + "/aceitar-convite#token=" + clinicToken));
    assertTrue(!verificationText.contains("localhost") && !clinicText.contains("localhost"));
  }

  private static String messageText(String id) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder()
            .uri(URI.create("http://" + host + ":" + apiPort + "/api/v1/message/" + id))
            .GET()
            .build();
    HttpResponse<String> response =
        HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertTrue(response.statusCode() == 200);
    return new ObjectMapper().readTree(response.body()).path("Text").asText();
  }
}
