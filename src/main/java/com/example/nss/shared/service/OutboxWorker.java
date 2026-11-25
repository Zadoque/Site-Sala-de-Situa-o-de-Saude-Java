package com.example.nss.shared.service;

import com.example.nss.shared.exception.MailDeliveryException;
import com.example.nss.shared.repository.OutboxRepository;
import com.example.nss.shared.repository.OutboxRepository.OutboxMessage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@ConditionalOnProperty(name = "nss.outbox.enabled", havingValue = "true")
public class OutboxWorker {
  private static final int MAX_ATTEMPTS = 6;
  private static final int[] RETRY_MINUTES = {1, 5, 15, 60, 240, 720};
  private final OutboxRepository repository;
  private final MailService mail;
  private final ObjectMapper json;
  private final MeterRegistry metrics;

  @Value("${nss.outbox.payload-secret}")
  private String outboxPayloadSecret;

  @Value("${api.frontend-url:https://nss.example.test}")
  private String frontendUrl = "https://nss.example.test";

  public OutboxWorker(OutboxRepository repository, MailService mail, ObjectMapper json) {
    this(repository, mail, json, new SimpleMeterRegistry());
  }

  @Autowired
  public OutboxWorker(
      OutboxRepository repository, MailService mail, ObjectMapper json, MeterRegistry metrics) {
    this.repository = repository;
    this.mail = mail;
    this.json = json;
    this.metrics = metrics;
  }

  @Scheduled(fixedDelayString = "${nss.outbox.poll-ms:5000}")
  @Transactional
  public void deliver() {
    List<OutboxMessage> rows = repository.claimDue();
    for (OutboxMessage row : rows) deliverOne(row);
  }

  private void deliverOne(OutboxMessage row) {
    try {
      JsonNode payload = json.readTree(row.payload());
      String requestId = payload.path("requestId").asText("");
      String tokenCiphertext = payload.path("tokenCiphertext").asText("");
      EmailTemplateCatalog.Key key = templateKey(row.templateKey());
      Map<String, String> values = values(payload);
      if (key == EmailTemplateCatalog.Key.VERIFY_EMAIL) {
        if (tokenCiphertext.isBlank())
          throw new IllegalArgumentException("payload sem token protegido");
        String token = OutboxPayloadCrypto.decrypt(outboxPayloadSecret, tokenCiphertext);
        values = new java.util.HashMap<>(values);
        values.put(
            "actionUrl", frontendUrl.replaceAll("/$", "") + "/confirmar-acesso?token=" + token);
        String protocol = repository.accessRequestCode(UUID.fromString(requestId));
        values.put("protocol", protocol);
      }
      if ("CLINIC_INVITATION".equals(row.eventKey())) {
        if (tokenCiphertext.isBlank())
          throw new IllegalArgumentException("payload sem token protegido");
        String token = OutboxPayloadCrypto.decrypt(outboxPayloadSecret, tokenCiphertext);
        values = new java.util.HashMap<>(values);
        values.put(
            "actionUrl", frontendUrl.replaceAll("/$", "") + "/aceitar-convite#token=" + token);
      }
      mail.sendTemplate(row.recipient(), key, values);
      repository.markSent(row.id());
      metrics.counter("nss.outbox.delivery", "result", "sent").increment();
    } catch (Exception exception) {
      int attempts = row.attempts() + 1;
      if (attempts >= MAX_ATTEMPTS || isPermanentFailure(exception)) {
        repository.markPermanentFailure(row.id(), attempts, exception.getClass().getSimpleName());
        metrics.counter("nss.outbox.delivery", "result", "failed_permanent").increment();
      } else {
        repository.scheduleRetry(
            row.id(), attempts, retryDelayMinutes(attempts), exception.getClass().getSimpleName());
        metrics.counter("nss.outbox.delivery", "result", "retry").increment();
      }
      if (log.isWarnEnabled())
        log.warn("Falha ao entregar outbox {} (tentativa {})", row.id(), attempts);
    }
  }

  private boolean isPermanentFailure(Exception exception) {
    return exception instanceof MailDeliveryException mail && mail.isPermanentSmtpFailure();
  }

  int retryDelayMinutes(int attempt) {
    if (attempt < 1 || attempt > RETRY_MINUTES.length)
      throw new IllegalArgumentException("tentativa inválida");
    return RETRY_MINUTES[attempt - 1];
  }

  private EmailTemplateCatalog.Key templateKey(String raw) {
    String value =
        raw == null
            ? "VERIFY_EMAIL"
            : raw.trim().toUpperCase(java.util.Locale.ROOT).replace('-', '_');
    if (value.equals("VERIFY") || value.equals("ACCESS_REQUEST_VERIFY")) value = "VERIFY_EMAIL";
    return EmailTemplateCatalog.Key.valueOf(value);
  }

  private Map<String, String> values(JsonNode payload) {
    Map<String, String> values = new java.util.HashMap<>();
    JsonNode node = payload.path("values");
    if (node.isObject())
      node.fields()
          .forEachRemaining(
              entry -> {
                if (entry.getValue().isValueNode())
                  values.put(entry.getKey(), entry.getValue().asText());
              });
    return values;
  }
}
