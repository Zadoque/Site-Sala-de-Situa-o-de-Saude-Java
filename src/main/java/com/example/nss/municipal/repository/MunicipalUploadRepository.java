package com.example.nss.municipal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MunicipalUploadRepository {
  private final JdbcTemplate jdbc;

  public MunicipalUploadRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Long findUserId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, email);
  }

  public boolean isActiveMember(long userId, String municipality) {
    return jdbc.queryForObject(
            "SELECT count(*) FROM municipal.municipality_memberships WHERE user_id = ? AND municipality_ibge = ? AND status = 'ACTIVE'",
            Integer.class,
            userId,
            municipality)
        == 1;
  }

  public long maxUploadSize() {
    return jdbc.queryForObject(
        "SELECT max_size_bytes FROM municipal.upload_limits WHERE id = 1", Long.class);
  }

  public UUID findDuplicate(String municipality, String disease, String competence, String hash) {
    return jdbc
        .query(
            "SELECT id FROM municipal.uploads WHERE municipality_ibge=? AND disease_code=? AND competence=? AND sha256=? ORDER BY received_at LIMIT 1",
            (rs, row) -> rs.getObject(1, UUID.class),
            municipality,
            disease,
            competence,
            hash)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public void insertUpload(
      UUID id,
      String municipality,
      long actor,
      String disease,
      String competence,
      String filename,
      String objectKey,
      String mime,
      long size,
      long limit,
      String hash,
      String status,
      UUID supersedes,
      String invalidReason) {
    jdbc.update(
        "INSERT INTO municipal.uploads(id, municipality_ibge, submitter_user_id, disease_code, competence, original_filename, object_key, declared_mime, size_bytes, effective_limit_bytes, sha256, status, supersedes_upload_id, invalid_reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        id,
        municipality,
        actor,
        disease,
        competence,
        filename,
        objectKey,
        mime,
        size,
        limit,
        hash,
        status,
        supersedes,
        invalidReason);
  }

  public void enqueueReceived(String id, String municipality, String status, String recipient) {
    jdbc.update(
        "INSERT INTO messaging.outbox(id, event_key, template_key, recipient_email, payload, dedupe_key) VALUES (?, 'FILE_RECEIVED', 'FILE_RECEIVED', ?, ?::jsonb, ?)",
        UUID.randomUUID(),
        recipient,
        "{\"values\":{\"protocol\":\""
            + id
            + "\",\"municipality\":\""
            + municipality
            + "\",\"status\":\""
            + status
            + "\"}}",
        "file-received:" + id);
  }

  public void completeIdempotency(long actorId, UUID id, UUID key) {
    jdbc.update(
        "UPDATE operational.idempotency_records SET status='COMPLETED', http_status=201, resource_ref=?, completed_at=now() WHERE principal_key=? AND route_key='POST:/api/v1/municipal/uploads' AND idempotency_key=?",
        id.toString(),
        Long.toString(actorId),
        key);
  }

  public long count(String municipality, long actor, boolean broadScope) {
    String filter = municipality == null ? "" : " AND u.municipality_ibge = ?";
    String membership =
        broadScope
            ? ""
            : " AND EXISTS (SELECT 1 FROM municipal.municipality_memberships m WHERE m.user_id = ? AND m.municipality_ibge = u.municipality_ibge AND m.status = 'ACTIVE')";
    Object[] args =
        broadScope
            ? (municipality == null ? new Object[] {} : new Object[] {municipality})
            : (municipality == null ? new Object[] {actor} : new Object[] {municipality, actor});
    return jdbc.queryForObject(
        "SELECT count(*) FROM municipal.uploads u WHERE 1=1" + filter + membership,
        Long.class,
        args);
  }

  public List<MunicipalUploadRow> page(
      String municipality, long actor, boolean broadScope, int page, int size) {
    String filter = municipality == null ? "" : " AND u.municipality_ibge = ?";
    String membership =
        broadScope
            ? ""
            : " AND EXISTS (SELECT 1 FROM municipal.municipality_memberships m WHERE m.user_id = ? AND m.municipality_ibge = u.municipality_ibge AND m.status = 'ACTIVE')";
    Object[] args =
        broadScope
            ? (municipality == null
                ? new Object[] {size, (long) page * size}
                : new Object[] {municipality, size, (long) page * size})
            : (municipality == null
                ? new Object[] {actor, size, (long) page * size}
                : new Object[] {municipality, actor, size, (long) page * size});
    return jdbc.query(
        "SELECT u.id, u.municipality_ibge, u.disease_code, u.competence, u.sha256, u.status, u.supersedes_upload_id, u.effective_limit_bytes FROM municipal.uploads u WHERE 1=1"
            + filter
            + membership
            + " ORDER BY u.received_at DESC LIMIT ? OFFSET ?",
        this::map,
        args);
  }

  public MunicipalUploadRow find(UUID id, long actor, boolean broadScope) {
    String membership =
        broadScope
            ? ""
            : " AND EXISTS (SELECT 1 FROM municipal.municipality_memberships m WHERE m.user_id = ? AND m.municipality_ibge = u.municipality_ibge AND m.status = 'ACTIVE')";
    return jdbc.queryForObject(
        "SELECT u.id, u.municipality_ibge, u.disease_code, u.competence, u.sha256, u.status, u.supersedes_upload_id, u.effective_limit_bytes FROM municipal.uploads u WHERE u.id = ?"
            + membership,
        this::map,
        broadScope ? new Object[] {id} : new Object[] {id, actor});
  }

  public int validate(UUID id, String status, String reason) {
    return jdbc.update(
        "UPDATE municipal.uploads SET status = ?, validated_at = now(), invalid_reason = ? WHERE id = ? AND status IN ('RECEIVING','VALIDATING','QUARANTINED')",
        status,
        reason,
        id);
  }

  public void insertValidation(UUID id, String status, String decision, String reason, long actor) {
    jdbc.update(
        "INSERT INTO municipal.upload_validations(upload_id, validator_version, status, report_json) VALUES (?, 'nss-v1.5', ?, jsonb_build_object('decision', ?, 'reason', ?, 'actor', ?))",
        id,
        status,
        decision,
        reason,
        actor);
  }

  public DownloadRow findDownload(UUID id) {
    return jdbc.queryForObject(
        "SELECT object_key, status FROM municipal.uploads WHERE id = ?",
        (rs, index) -> new DownloadRow(rs.getString("object_key"), rs.getString("status")),
        id);
  }

  public IdempotencyRow idempotency(long actor, String route, UUID key) {
    return jdbc
        .query(
            "SELECT request_sha256, status, resource_ref FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=?",
            (rs, row) ->
                new IdempotencyRow(
                    rs.getString("request_sha256"),
                    rs.getString("status"),
                    rs.getString("resource_ref")),
            Long.toString(actor),
            route,
            key)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public boolean insertIdempotency(long actor, String route, UUID key, String fingerprint) {
    return jdbc.update(
            "INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,expires_at) VALUES (?,?,?,?, 'PROCESSING',now()+interval '24 hours') ON CONFLICT DO NOTHING",
            Long.toString(actor),
            route,
            key,
            fingerprint)
        == 1;
  }

  @SuppressWarnings("PMD.UnusedFormalParameter")
  private MunicipalUploadRow map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new MunicipalUploadRow(
        rs.getObject("id", UUID.class),
        rs.getString("municipality_ibge"),
        rs.getString("disease_code"),
        rs.getString("competence"),
        rs.getString("sha256"),
        rs.getString("status"),
        rs.getObject("supersedes_upload_id", UUID.class),
        rs.getLong("effective_limit_bytes"));
  }

  public record DownloadRow(String objectKey, String status) {}

  public record IdempotencyRow(String fingerprint, String status, String resourceRef) {}
}
