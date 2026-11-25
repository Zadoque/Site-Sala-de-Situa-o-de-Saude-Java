package com.example.nss.shared.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OutboxRepository {
  private final JdbcTemplate jdbc;

  public OutboxRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<OutboxMessage> claimDue() {
    return jdbc.query(
        "SELECT id, event_key, recipient_email, payload, template_key, attempts FROM messaging.outbox WHERE status = 'PENDING' AND next_attempt_at <= now() ORDER BY created_at LIMIT 10 FOR UPDATE SKIP LOCKED",
        (rs, row) ->
            new OutboxMessage(
                rs.getObject("id", UUID.class),
                rs.getString("event_key"),
                rs.getString("recipient_email"),
                rs.getString("payload"),
                rs.getString("template_key"),
                rs.getInt("attempts")));
  }

  public String accessRequestCode(UUID requestId) {
    return jdbc.queryForObject(
        "SELECT request_code FROM identity.access_requests WHERE id = ?", String.class, requestId);
  }

  public void markSent(UUID id) {
    jdbc.update(
        "UPDATE messaging.outbox SET status = 'SENT', sent_at = now(), attempts = attempts + 1, payload = payload - 'tokenCiphertext' WHERE id = ?",
        id);
  }

  public void markPermanentFailure(UUID id, int attempts, String errorClass) {
    jdbc.update(
        "UPDATE messaging.outbox SET status = 'FAILED_PERMANENT', attempts = ?, last_error_class = ?, payload = payload - 'tokenCiphertext' WHERE id = ?",
        attempts,
        errorClass,
        id);
  }

  public void scheduleRetry(UUID id, int attempts, int delayMinutes, String errorClass) {
    jdbc.update(
        "UPDATE messaging.outbox SET attempts = ?, next_attempt_at = now() + (? * interval '1 minute'), last_error_class = ? WHERE id = ?",
        attempts,
        delayMinutes,
        errorClass,
        id);
  }

  public record OutboxMessage(
      UUID id,
      String eventKey,
      String recipient,
      String payload,
      String templateKey,
      int attempts) {}
}
