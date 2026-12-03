package com.example.nss.user.repository;

import com.example.nss.user.entity.AccessRequestStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccessRequestRepository {
  private final JdbcTemplate jdbc;

  public boolean claimPublicSubmission(String principal, UUID key, String requestHash) {
    var claimed =
        jdbc.query(
            "INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,expires_at) "
                + "VALUES (?, 'POST:/api/public/access-requests', ?, ?, 'PROCESSING', now()+interval '24 hours') "
                + "ON CONFLICT (principal_key,route_key,idempotency_key) DO UPDATE SET request_sha256=EXCLUDED.request_sha256,status='PROCESSING',response_body=NULL,http_status=NULL,completed_at=NULL,expires_at=EXCLUDED.expires_at "
                + "WHERE operational.idempotency_records.expires_at <= now() RETURNING 1",
            (rs, row) -> rs.getInt(1),
            principal,
            key,
            requestHash);
    if (!claimed.isEmpty()) return true;
    String[] existing =
        jdbc.query(
            "SELECT request_sha256,status FROM operational.idempotency_records WHERE principal_key=? AND route_key='POST:/api/public/access-requests' AND idempotency_key=?",
            rs -> {
              if (!rs.next()) return null;
              return new String[] {rs.getString(1), rs.getString(2)};
            },
            principal,
            key);
    if (existing == null || !requestHash.equals(existing[0]) || !"COMPLETED".equals(existing[1]))
      throw new com.example.nss.shared.exception.IdempotencyConflictException();
    return false;
  }

  public PublicSubmissionReplay publicSubmissionReplay(String principal, UUID key) {
    return jdbc.query(
        "SELECT response_body->>'protocol' protocol,response_body->>'trackingSecretCiphertext' secret FROM operational.idempotency_records "
            + "WHERE principal_key=? AND route_key='POST:/api/public/access-requests' AND idempotency_key=? AND status='COMPLETED'",
        rs ->
            rs.next()
                ? new PublicSubmissionReplay(rs.getString("protocol"), rs.getString("secret"))
                : null,
        principal,
        key);
  }

  public void completePublicSubmission(
      String principal, UUID key, String protocol, String encryptedSecret) {
    if (jdbc.update(
            "UPDATE operational.idempotency_records SET status='COMPLETED',http_status=202,response_body=jsonb_build_object('protocol',?::text,'trackingSecretCiphertext',?::text),resource_ref=?,completed_at=now() "
                + "WHERE principal_key=? AND route_key='POST:/api/public/access-requests' AND idempotency_key=? AND status='PROCESSING'",
            protocol,
            encryptedSecret,
            protocol,
            principal,
            key)
        != 1) throw new IllegalStateException("registro de idempotência pública não foi concluído");
  }

  public record PublicSubmissionReplay(String protocol, String encryptedTrackingSecret) {}

  public AccessRequestRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Long rejectionRetrySeconds(String email) {
    return jdbc
        .query(
            "SELECT GREATEST(1, EXTRACT(EPOCH FROM (decided_at + interval '72 hours' - now()))::bigint) FROM identity.access_requests WHERE email_normalized=? AND status='REJECTED' AND decided_at > now() - interval '72 hours' ORDER BY decided_at DESC LIMIT 1",
            (rs, row) -> rs.getLong(1),
            email)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public long recentVerifiedRequestCount(String email) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM identity.access_requests WHERE email_normalized=? AND verified_at IS NOT NULL AND submitted_at > now() - interval '30 days'",
        Long.class,
        email);
  }

  public Optional<TrackingRow> findTracking(String tokenHash, String protocol) {
    return jdbc
        .query(
            "SELECT ar.id, ar.status, ar.submitted_at, ar.verified_at FROM identity.access_requests ar JOIN identity.one_time_tokens t ON t.subject_id = ar.id::text AND t.purpose = 'REQUEST_TRACKING' AND t.token_hash = ? AND t.consumed_at IS NULL AND t.revoked_at IS NULL AND t.expires_at > now() WHERE ar.request_code = ?",
            (rs, row) ->
                new TrackingRow(
                    rs.getObject("id", UUID.class),
                    rs.getString("status"),
                    rs.getTimestamp("submitted_at").toInstant(),
                    rs.getTimestamp("verified_at") == null
                        ? null
                        : rs.getTimestamp("verified_at").toInstant()),
            tokenHash,
            protocol)
        .stream()
        .findFirst();
  }

  public long countPending() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM identity.access_requests WHERE status = 'PENDING_REVIEW'",
        Long.class);
  }

  public List<AccessRequestStatus> findPending(int page, int size) {
    return jdbc.query(
        "SELECT id, status, submitted_at, verified_at, applicant_name, email_normalized, justification, requested_permissions, approved_permissions FROM identity.access_requests WHERE status = 'PENDING_REVIEW' ORDER BY submitted_at ASC LIMIT ? OFFSET ?",
        (rs, row) ->
            new AccessRequestStatus(
                rs.getObject("id", UUID.class),
                rs.getString("status"),
                rs.getTimestamp("submitted_at").toInstant(),
                rs.getTimestamp("verified_at") == null
                    ? null
                    : rs.getTimestamp("verified_at").toInstant(),
                rs.getString("applicant_name"),
                rs.getString("email_normalized"),
                rs.getString("justification"),
                textArray(rs.getArray("requested_permissions")),
                textArray(rs.getArray("approved_permissions"))),
        size,
        (long) page * size);
  }

  public Optional<String> lockVerificationSubject(String tokenHash) {
    return jdbc
        .query(
            "SELECT subject_id FROM identity.one_time_tokens WHERE purpose = 'VERIFY_EMAIL' AND token_hash = ? AND consumed_at IS NULL AND revoked_at IS NULL AND expires_at > now() FOR UPDATE",
            (rs, row) -> rs.getString("subject_id"),
            tokenHash)
        .stream()
        .findFirst();
  }

  public int markVerified(UUID requestId) {
    return jdbc.update(
        "UPDATE identity.access_requests SET status = 'PENDING_REVIEW', verified_at = now(), version = version + 1 WHERE id = ? AND status = 'AWAITING_EMAIL'",
        requestId);
  }

  public void consumeVerificationToken(String tokenHash) {
    jdbc.update(
        "UPDATE identity.one_time_tokens SET consumed_at = now() WHERE token_hash = ?", tokenHash);
  }

  public VerificationRecipient verificationRecipient(UUID requestId) {
    return jdbc.queryForObject(
        "SELECT email_normalized, request_code FROM identity.access_requests WHERE id = ?",
        (rs, row) -> new VerificationRecipient(rs.getString(1), rs.getString(2)),
        requestId);
  }

  public void enqueueReview(UUID requestId, String email, String protocol) {
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'ACCESS_REQUEST_REVIEW', 'ACCESS_REQUEST_REVIEW', ?, ?::jsonb, ?)",
        UUID.randomUUID(),
        email,
        "{\"values\":{\"protocol\":\"" + protocol + "\",\"status\":\"PENDING_REVIEW\"}}",
        "access-request-review:" + requestId);
  }

  public Optional<PendingVerification> lockPendingVerification(String protocol) {
    return jdbc
        .query(
            "SELECT id,email_normalized FROM identity.access_requests WHERE request_code=? AND status='AWAITING_EMAIL' FOR UPDATE",
            (rs, row) ->
                new PendingVerification(
                    rs.getObject("id", UUID.class), rs.getString("email_normalized")),
            protocol)
        .stream()
        .findFirst();
  }

  public void revokeActiveVerificationTokens(UUID requestId) {
    jdbc.update(
        "UPDATE identity.one_time_tokens SET revoked_at=now() WHERE subject_id=? AND purpose='VERIFY_EMAIL' AND consumed_at IS NULL AND revoked_at IS NULL",
        requestId.toString());
  }

  public void enqueueVerification(
      UUID requestId, UUID tokenId, String email, String tokenHash, String encryptedToken) {
    jdbc.update(
        "INSERT INTO identity.one_time_tokens(id,purpose,subject_id,token_hash,email_normalized,expires_at) VALUES(?, 'VERIFY_EMAIL', ?, ?, ?, now() + interval '24 hours')",
        tokenId,
        requestId.toString(),
        tokenHash,
        email);
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'ACCESS_REQUEST_VERIFY', 'access-request-verify', ?, ?::jsonb, ?)",
        UUID.randomUUID(),
        email,
        "{\"requestId\":\"" + requestId + "\",\"tokenCiphertext\":\"" + encryptedToken + "\"}",
        "access-request-verify:" + requestId + ":" + tokenId);
  }

  public void saveSubmission(
      UUID requestId,
      String protocol,
      String email,
      String name,
      String reason,
      List<String> requestedPermissions,
      UUID verifyTokenId,
      String verifyTokenHash,
      UUID trackingTokenId,
      String trackingTokenHash,
      String encryptedToken) {
    jdbc.update(
        "INSERT INTO identity.access_requests (id, request_code, email_normalized, applicant_name, justification, requested_permissions, status) VALUES (?, ?, ?, ?, ?, string_to_array(?, ','), 'AWAITING_EMAIL')",
        requestId,
        protocol,
        email,
        name,
        reason,
        String.join(",", requestedPermissions));
    jdbc.update(
        "INSERT INTO identity.one_time_tokens (id, purpose, subject_id, token_hash, email_normalized, expires_at) VALUES (?, 'VERIFY_EMAIL', ?, ?, ?, now() + interval '24 hours')",
        verifyTokenId,
        requestId.toString(),
        verifyTokenHash,
        email);
    jdbc.update(
        "INSERT INTO identity.one_time_tokens (id, purpose, subject_id, token_hash, email_normalized, expires_at) VALUES (?, 'REQUEST_TRACKING', ?, ?, ?, now() + interval '30 days')",
        trackingTokenId,
        requestId.toString(),
        trackingTokenHash,
        email);
    jdbc.update(
        "INSERT INTO messaging.outbox (id, event_key, template_key, recipient_email, payload, dedupe_key) VALUES (?, 'ACCESS_REQUEST_VERIFY', 'access-request-verify', ?, ?::jsonb, ?)",
        UUID.randomUUID(),
        email,
        "{\"requestId\":\"" + requestId + "\",\"tokenCiphertext\":\"" + encryptedToken + "\"}",
        "access-request-verify:" + requestId);
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'ACCESS_REQUEST_RECEIVED', 'ACCESS_REQUEST_RECEIVED', ?, ?::jsonb, ?)",
        UUID.randomUUID(),
        email,
        "{\"values\":{\"protocol\":\"" + protocol + "\"}}",
        "access-request-received:" + requestId);
  }

  public String findRecipient(UUID requestId) {
    return jdbc.queryForObject(
        "SELECT email_normalized FROM identity.access_requests WHERE id = ?",
        String.class,
        requestId);
  }

  public boolean claimDecision(String principal, String route, UUID key, String requestHash) {
    var claimed =
        jdbc.query(
            "INSERT INTO operational.idempotency_records(principal_key, route_key, idempotency_key, request_sha256, status, expires_at) VALUES (?, ?, ?, ?, 'PROCESSING', now() + interval '24 hours') ON CONFLICT (principal_key, route_key, idempotency_key) DO UPDATE SET request_sha256=EXCLUDED.request_sha256, status='PROCESSING', http_status=NULL, completed_at=NULL, expires_at=EXCLUDED.expires_at WHERE operational.idempotency_records.expires_at <= now() RETURNING 1",
            (rs, row) -> rs.getInt(1),
            principal,
            route,
            key,
            requestHash);
    if (!claimed.isEmpty()) return true;
    var existing =
        jdbc
            .query(
                "SELECT request_sha256, status FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=?",
                (rs, row) -> new String[] {rs.getString("request_sha256"), rs.getString("status")},
                principal,
                route,
                key)
            .stream()
            .findFirst();
    if (existing.isEmpty()
        || !requestHash.equals(existing.get()[0])
        || !"COMPLETED".equals(existing.get()[1]))
      throw new com.example.nss.shared.exception.IdempotencyConflictException();
    return false;
  }

  public int updateDecision(
      UUID id, String status, String decision, String reason, List<String> approvedPermissions) {
    return jdbc.update(
        "UPDATE identity.access_requests SET status = ?, decided_at = now(), public_decision = ?, internal_reason = ?, approved_permissions = string_to_array(?, ','), version = version + 1 WHERE id = ? AND status = 'PENDING_REVIEW'",
        status,
        decision,
        reason,
        String.join(",", approvedPermissions),
        id);
  }

  public void extendTrackingTokens(UUID requestId) {
    jdbc.update(
        "UPDATE identity.one_time_tokens SET expires_at = now() + interval '30 days' WHERE subject_id = ? AND purpose = 'REQUEST_TRACKING' AND consumed_at IS NULL AND revoked_at IS NULL",
        requestId.toString());
  }

  public void linkUser(UUID requestId, long userId) {
    jdbc.update("UPDATE identity.access_requests SET user_id = ? WHERE id = ?", userId, requestId);
  }

  public List<String> requestedPermissions(UUID requestId) {
    return jdbc.queryForObject(
        "SELECT requested_permissions FROM identity.access_requests WHERE id = ?",
        (rs, row) -> textArray(rs.getArray(1)),
        requestId);
  }

  public void assignRole(UUID requestId, String role, String principal) {
    jdbc.update(
        "INSERT INTO identity.user_roles(user_id, role_id, assigned_by) SELECT ar.user_id, r.id, actor.id FROM identity.access_requests ar JOIN identity.roles r ON r.code = ? CROSS JOIN public.users actor WHERE ar.id = ? AND actor.email = ? AND ar.user_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM identity.user_roles ur WHERE ur.user_id = ar.user_id AND ur.role_id = r.id AND ur.status = 'ACTIVE')",
        role,
        requestId,
        principal);
  }

  public void assignGrant(UUID requestId, String permission, String principal, String reason) {
    jdbc.update(
        "INSERT INTO identity.user_grants(user_id, permission_code, granted_by, reason) SELECT ar.user_id, ?, actor.id, ? FROM identity.access_requests ar CROSS JOIN public.users actor WHERE ar.id = ? AND actor.email = ? AND ar.user_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM identity.user_grants ug WHERE ug.user_id = ar.user_id AND ug.permission_code = ? AND ug.status = 'ACTIVE' AND ug.scope_id IS NULL)",
        permission,
        reason,
        requestId,
        principal,
        permission);
  }

  public void enqueueDecision(UUID requestId, String templateKey, String recipient, String values) {
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, ?, ?, ?, ?::jsonb, ?)",
        UUID.randomUUID(),
        "ACCESS_REQUEST_" + templateKey,
        templateKey,
        recipient,
        "{\"values\":{" + values + "}}",
        "access-request:" + requestId + ":" + templateKey);
  }

  public void completeDecision(String principal, String route, UUID key) {
    jdbc.update(
        "UPDATE operational.idempotency_records SET status = 'COMPLETED', http_status = 200, completed_at = now() WHERE principal_key = ? AND route_key = ? AND idempotency_key = ?",
        principal,
        route,
        key);
  }

  public void auditDecision(UUID requestId, String decision) {
    jdbc.update(
        "INSERT INTO audit.user_activity_events(event_code, result, resource_type, resource_id, metadata) VALUES ('ACCESS_REQUEST_DECISION', 'SUCCESS', 'ACCESS_REQUEST', ?, ?::jsonb)",
        requestId.toString(),
        "{\"decision\":\"" + decision + "\"}");
  }

  public AccessRequestStatus findStatus(UUID requestId) {
    return jdbc.queryForObject(
        "SELECT id, status, submitted_at, verified_at, applicant_name, email_normalized, justification, requested_permissions, approved_permissions FROM identity.access_requests WHERE id = ?",
        (rs, row) ->
            new AccessRequestStatus(
                rs.getObject("id", UUID.class),
                rs.getString("status"),
                rs.getTimestamp("submitted_at").toInstant(),
                rs.getTimestamp("verified_at") == null
                    ? null
                    : rs.getTimestamp("verified_at").toInstant(),
                rs.getString("applicant_name"),
                rs.getString("email_normalized"),
                rs.getString("justification"),
                textArray(rs.getArray("requested_permissions")),
                textArray(rs.getArray("approved_permissions"))),
        requestId);
  }

  private static List<String> textArray(java.sql.Array array) throws java.sql.SQLException {
    if (array == null) return List.of();
    try {
      return java.util.Arrays.asList((String[]) array.getArray());
    } finally {
      array.free();
    }
  }

  public record TrackingRow(UUID id, String status, Instant submittedAt, Instant verifiedAt) {}

  public record VerificationRecipient(String email, String protocol) {}

  public record PendingVerification(UUID id, String email) {}
}
