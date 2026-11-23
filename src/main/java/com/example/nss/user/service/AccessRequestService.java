package com.example.nss.user.service;

import com.example.nss.user.entity.AccessDecisionCommand;
import com.example.nss.user.entity.AccessRequestCommand;
import com.example.nss.user.entity.AccessRequestPage;
import com.example.nss.user.entity.AccessRequestStatus;
import com.example.nss.user.entity.AccessRequestSubmission;
import com.example.nss.user.entity.AccessRequestTracking;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.List;
import java.time.Instant;
import java.util.Base64;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import com.example.nss.user.exception.AccessRequestTrackingNotFoundException;
import com.example.nss.user.exception.RateLimitExceededException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccessRequestService {
  private final JdbcTemplate jdbc;
  private final TokenGenerator tokenGenerator;
  @Value("${nss.outbox.payload-secret}")
  private String outboxPayloadSecret;

  @Transactional
  public AccessRequestSubmission submit(AccessRequestCommand input) {
    UUID requestId = UUID.randomUUID();
    String protocol = "NSS-" + requestId.toString().replace("-", "").substring(0, 12).toUpperCase();
    String email = input.email().trim().toLowerCase(java.util.Locale.ROOT);
    enforceSubmissionPolicy(email);
    String rawToken = newToken();
    String trackingSecret = newToken();
    UUID tokenId = UUID.randomUUID();
    String tokenHash = sha256(rawToken);
    jdbc.update(
        "INSERT INTO identity.access_requests "
            + "(id, request_code, email_normalized, applicant_name, justification, desired_role, status) "
            + "VALUES (?, ?, ?, ?, ?, ?, 'AWAITING_EMAIL')",
        requestId,
        protocol,
        email,
        input.name().trim(),
        input.reason().trim(),
        input.requestedRole().trim());
    jdbc.update(
        "INSERT INTO identity.one_time_tokens "
            + "(id, purpose, subject_id, token_hash, email_normalized, expires_at) "
            + "VALUES (?, 'VERIFY_EMAIL', ?, ?, ?, now() + interval '24 hours')",
        tokenId,
        requestId.toString(),
        tokenHash,
        email);
    jdbc.update(
        "INSERT INTO identity.one_time_tokens "
            + "(id, purpose, subject_id, token_hash, email_normalized, expires_at) "
            + "VALUES (?, 'REQUEST_TRACKING', ?, ?, ?, now() + interval '30 days')",
        UUID.randomUUID(),
        requestId.toString(),
        sha256(trackingSecret),
        email);
    jdbc.update(
        "INSERT INTO messaging.outbox "
            + "(id, event_key, template_key, recipient_email, payload, dedupe_key) "
            + "VALUES (?, 'ACCESS_REQUEST_VERIFY', 'access-request-verify', ?, ?::jsonb, ?)",
        UUID.randomUUID(),
        email,
        "{\"requestId\":\"" + requestId + "\",\"tokenCiphertext\":\"" + com.example.nss.shared.service.OutboxPayloadCrypto.encrypt(outboxPayloadSecret, rawToken) + "\"}",
        "access-request-verify:" + requestId);
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'ACCESS_REQUEST_RECEIVED', 'ACCESS_REQUEST_RECEIVED', ?, ?::jsonb, ?)",
        UUID.randomUUID(), email, "{\"values\":{\"protocol\":\"" + protocol + "\"}}", "access-request-received:" + requestId);
    return new AccessRequestSubmission(protocol, trackingSecret);
  }

  private void enforceSubmissionPolicy(String email) {
    List<Long> rejectedRetry = jdbc.query(
        "SELECT GREATEST(1, EXTRACT(EPOCH FROM (decided_at + interval '72 hours' - now()))::bigint) "
            + "FROM identity.access_requests WHERE email_normalized=? AND status='REJECTED' "
            + "AND decided_at > now() - interval '72 hours' ORDER BY decided_at DESC LIMIT 1",
        (rs, row) -> rs.getLong(1), email);
    if (!rejectedRetry.isEmpty()) throw new RateLimitExceededException(rejectedRetry.getFirst());
    List<Long> confirmed = jdbc.query(
        "SELECT count(*) FROM identity.access_requests WHERE email_normalized=? "
            + "AND verified_at IS NOT NULL AND submitted_at > now() - interval '30 days'",
        (rs, row) -> rs.getLong(1), email);
    if (!confirmed.isEmpty() && confirmed.getFirst() >= 3) throw new RateLimitExceededException(30L * 24 * 60 * 60);
  }

  @Transactional(readOnly = true)
  public AccessRequestTracking tracking(String protocol, String secret) {
    List<AccessRequestTracking> rows = jdbc.query(
        "SELECT ar.id, ar.status, ar.submitted_at, ar.verified_at "
            + "FROM identity.access_requests ar JOIN identity.one_time_tokens t ON t.subject_id = ar.id::text "
            + "AND t.purpose = 'REQUEST_TRACKING' AND t.token_hash = ? "
            + "AND t.consumed_at IS NULL AND t.revoked_at IS NULL AND t.expires_at > now() "
            + "WHERE ar.request_code = ?",
        (rs, row) -> new AccessRequestTracking(
            rs.getObject("id", UUID.class),
            rs.getString("status"),
            rs.getTimestamp("submitted_at").toInstant(),
            rs.getTimestamp("verified_at") == null ? null : rs.getTimestamp("verified_at").toInstant()),
        sha256(secret), protocol.trim());
    if (rows.isEmpty()) throw new AccessRequestTrackingNotFoundException();
    return rows.getFirst();
  }

  @Transactional
  public void verify(String rawToken) {
    String hash = sha256(rawToken);
    List<String> subjects =
        jdbc.query(
            "SELECT subject_id FROM identity.one_time_tokens "
                + "WHERE purpose = 'VERIFY_EMAIL' AND token_hash = ? "
                + "AND consumed_at IS NULL AND revoked_at IS NULL AND expires_at > now() FOR UPDATE",
            (rs, row) -> rs.getString("subject_id"),
            hash);
    if (subjects.isEmpty()) throw new AccessVerificationExpiredException();
    UUID requestId = UUID.fromString(subjects.getFirst());
    int updated =
        jdbc.update(
            "UPDATE identity.access_requests SET status = 'PENDING_REVIEW', verified_at = now(), version = version + 1 "
                + "WHERE id = ? AND status = 'AWAITING_EMAIL'",
            requestId);
    if (updated != 1) throw new AccessVerificationExpiredException();
    jdbc.update(
        "UPDATE identity.one_time_tokens SET consumed_at = now() WHERE token_hash = ?",
        hash);
    String[] request = jdbc.queryForObject("SELECT email_normalized, request_code FROM identity.access_requests WHERE id = ?", (rs, row) -> new String[] {rs.getString(1), rs.getString(2)}, requestId);
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'ACCESS_REQUEST_REVIEW', 'ACCESS_REQUEST_REVIEW', ?, ?::jsonb, ?)",
        UUID.randomUUID(), request[0], "{\"values\":{\"protocol\":\"" + jsonValue(request[1]) + "\",\"status\":\"PENDING_REVIEW\"}}", "access-request-review:" + requestId);
  }

  @Transactional
  public void resendVerification(String protocol) {
    List<PendingVerification> rows = jdbc.query(
        "SELECT id,email_normalized FROM identity.access_requests WHERE request_code=? AND status='AWAITING_EMAIL' FOR UPDATE",
        (rs, row) -> new PendingVerification(rs.getObject("id", UUID.class), rs.getString("email_normalized")), protocol.trim());
    if (rows.isEmpty()) return;
    PendingVerification request = rows.getFirst();
    String rawToken = newToken();
    UUID tokenId = UUID.randomUUID();
    jdbc.update("UPDATE identity.one_time_tokens SET revoked_at=now() WHERE subject_id=? AND purpose='VERIFY_EMAIL' AND consumed_at IS NULL AND revoked_at IS NULL", request.id().toString());
    jdbc.update("INSERT INTO identity.one_time_tokens(id,purpose,subject_id,token_hash,email_normalized,expires_at) VALUES(?, 'VERIFY_EMAIL', ?, ?, ?, now() + interval '24 hours')",
        tokenId, request.id().toString(), sha256(rawToken), request.email());
    jdbc.update("INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'ACCESS_REQUEST_VERIFY', 'access-request-verify', ?, ?::jsonb, ?)",
        UUID.randomUUID(), request.email(), "{\"requestId\":\"" + request.id() + "\",\"tokenCiphertext\":\"" + com.example.nss.shared.service.OutboxPayloadCrypto.encrypt(outboxPayloadSecret, rawToken) + "\"}",
        "access-request-verify:" + request.id() + ":" + tokenId);
  }

  private String newToken() {
    byte[] bytes = new byte[32];
    tokenGenerator.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  @Transactional(readOnly = true)
  public AccessRequestPage pending(int page, int size) {
    if (page < 0 || size < 1 || size > 20) {
      throw new IllegalArgumentException("page deve ser >= 0 e size deve estar entre 1 e 20");
    }
    long total =
        jdbc.queryForObject(
            "SELECT count(*) FROM identity.access_requests WHERE status = 'PENDING_REVIEW'",
            Long.class);
    List<AccessRequestStatus> items =
        jdbc.query(
            "SELECT id, status, submitted_at, verified_at FROM identity.access_requests "
                + "WHERE status = 'PENDING_REVIEW' ORDER BY submitted_at ASC LIMIT ? OFFSET ?",
            (rs, row) ->
                new AccessRequestStatus(
                    rs.getObject("id", UUID.class),
                    rs.getString("status"),
                    rs.getTimestamp("submitted_at").toInstant(),
                    rs.getTimestamp("verified_at") == null
                        ? null
                        : rs.getTimestamp("verified_at").toInstant()),
            size,
            page * size);
    int pages = (int) Math.ceil((double) total / size);
    return new AccessRequestPage(items, page, size, total);
  }

  @Transactional
  public AccessRequestStatus decide(UUID requestId, AccessDecisionCommand input, String idempotencyKey, String principal) {
    UUID key;
    try {
      key = UUID.fromString(idempotencyKey);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("Idempotency-Key deve ser UUID");
    }
    String recipient = jdbc.queryForObject("SELECT email_normalized FROM identity.access_requests WHERE id = ?", String.class, requestId);
    jdbc.update(
        "INSERT INTO operational.idempotency_records(principal_key, route_key, idempotency_key, request_sha256, status, expires_at) "
            + "VALUES (?, ?, ?, ?, 'PROCESSING', now() + interval '24 hours')",
        principal,
        "POST:/api/v1/access-requests/" + requestId + "/decision",
        key,
        sha256(input.decision() + "\u0000" + input.reason() + "\u0000" + input.targetRoles()));
    String decision = input.decision().trim().toUpperCase(java.util.Locale.ROOT);
    if (!decision.equals("APPROVE") && !decision.equals("REJECT")) {
      throw new IllegalArgumentException("decision deve ser APPROVE ou REJECT");
    }
    String status = decision.equals("APPROVE") ? "APPROVED" : "REJECTED";
    List<String> effectiveRoles = List.of();
    int changed =
        jdbc.update(
            "UPDATE identity.access_requests SET status = ?, decided_at = now(), public_decision = ?, "
                + "internal_reason = ?, version = version + 1 WHERE id = ? AND status = 'PENDING_REVIEW'",
            status,
            decision,
            input.reason(),
            requestId);
    if (changed != 1) throw new org.springframework.dao.DataIntegrityViolationException("Solicitação já decidida ou inexistente");
    if (decision.equals("APPROVE")) {
      jdbc.update(
          "UPDATE identity.access_requests ar SET user_id = (SELECT u.id FROM public.users u WHERE lower(u.email) = ar.email_normalized) "
              + "WHERE ar.id = ?",
          requestId);
      effectiveRoles = input.targetRoles() == null || input.targetRoles().isEmpty()
          ? jdbc.queryForList("SELECT desired_role FROM identity.access_requests WHERE id = ?", String.class, requestId)
          : input.targetRoles();
      for (String role : effectiveRoles) {
        jdbc.update(
            "INSERT INTO identity.user_roles(user_id, role_id, assigned_by) "
                + "SELECT ar.user_id, r.id, actor.id FROM identity.access_requests ar "
                + "JOIN identity.roles r ON r.code = ? CROSS JOIN public.users actor "
                + "WHERE ar.id = ? AND actor.email = ? AND ar.user_id IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM identity.user_roles ur WHERE ur.user_id = ar.user_id AND ur.role_id = r.id AND ur.status = 'ACTIVE')",
            role,
            requestId,
            principal);
      }
    }
    String templateKey = decision.equals("APPROVE") ? "ACCESS_APPROVED" : "ACCESS_DENIED";
    String values = decision.equals("APPROVE")
        ? "\"roles\":\"" + jsonValue(String.join(", ", effectiveRoles)) + "\",\"status\":\"APPROVED\""
        : "\"reason\":\"" + jsonValue(input.reason()) + "\",\"status\":\"REJECTED\"";
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, ?, ?, ?, ?::jsonb, ?)",
        UUID.randomUUID(), "ACCESS_REQUEST_" + templateKey, templateKey, recipient,
        "{\"values\":{" + values + "}}", "access-request:" + requestId + ":" + templateKey);
    jdbc.update(
        "UPDATE operational.idempotency_records SET status = 'COMPLETED', http_status = 200, completed_at = now() "
            + "WHERE principal_key = ? AND route_key = ? AND idempotency_key = ?",
        principal,
        "POST:/api/v1/access-requests/" + requestId + "/decision",
        key);
    jdbc.update(
        "INSERT INTO audit.user_activity_events(event_code, result, resource_type, resource_id, metadata) "
            + "VALUES ('ACCESS_REQUEST_DECISION', 'SUCCESS', 'ACCESS_REQUEST', ?, ?::jsonb)",
        requestId.toString(),
        "{\"decision\":\"" + decision + "\"}");
    return jdbc.queryForObject(
        "SELECT id, status, submitted_at, verified_at FROM identity.access_requests WHERE id = ?",
        (rs, row) ->
            new AccessRequestStatus(
                rs.getObject("id", UUID.class),
                rs.getString("status"),
                rs.getTimestamp("submitted_at").toInstant(),
                rs.getTimestamp("verified_at") == null ? null : rs.getTimestamp("verified_at").toInstant()),
        requestId);
  }

  private String sha256(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponível", exception);
    }
  }
  private String jsonValue(String value) {
    return (value == null ? "" : value).replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
  }
  private record PendingVerification(UUID id, String email) {}
}
