package com.example.nss.municipal.service;

import com.example.nss.municipal.dto.MunicipalUploadResponse;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MunicipalUploadService {
  private final JdbcTemplate jdbc;
  private final Path uploadRoot;

  public MunicipalUploadService(JdbcTemplate jdbc, @Value("${nss.municipal-upload-root:/data/municipal-uploads}") String uploadRoot) {
    this.jdbc = jdbc;
    this.uploadRoot = Path.of(uploadRoot).toAbsolutePath().normalize();
  }

  @Transactional
  public MunicipalUploadResponse receive(String municipality, String disease, String competence, MultipartFile file, UUID supersedes, String principal) {
    if (file.isEmpty() || !municipality.matches("[0-9]{7}") || !competence.matches("\\d{4}-(0[1-9]|1[0-2])")) throw new IllegalArgumentException("Metadados do upload inválidos");
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    int member = jdbc.queryForObject("SELECT count(*) FROM municipal.municipality_memberships WHERE user_id = ? AND municipality_ibge = ? AND status = 'ACTIVE'", Integer.class, actor, municipality);
    if (member != 1) throw new org.springframework.security.access.AccessDeniedException("Vínculo municipal ativo necessário");
    long limit = jdbc.queryForObject("SELECT max_size_bytes FROM municipal.upload_limits WHERE id = 1", Long.class);
    if (file.getSize() > limit) throw new IllegalArgumentException("Arquivo excede a quota configurada");
    String hash = hash(file);
    if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM municipal.uploads WHERE municipality_ibge=? AND disease_code=? AND competence=? AND sha256=?)", Boolean.class, municipality, disease, competence, hash))) {
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Arquivo idêntico já recebido para esta competência");
    }
    UUID id = UUID.randomUUID();
    String safetyReason = MunicipalUploadSafety.quarantineReason(file);
    String status = safeExtension(file.getOriginalFilename()) && safetyReason == null ? "VALIDATING" : "QUARANTINED";
    String objectKey = "municipal/" + id;
    Path stored = uploadRoot.resolve(objectKey).normalize();
    if (!stored.startsWith(uploadRoot)) throw new IllegalArgumentException("Caminho de armazenamento inválido");
    try {
      Files.createDirectories(stored.getParent());
      file.transferTo(stored);
      jdbc.update("INSERT INTO municipal.uploads(id, municipality_ibge, submitter_user_id, disease_code, competence, original_filename, object_key, declared_mime, size_bytes, effective_limit_bytes, sha256, status, supersedes_upload_id, invalid_reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", id, municipality, actor, disease, competence, file.getOriginalFilename(), objectKey, file.getContentType(), file.getSize(), limit, hash, status, supersedes, status.equals("QUARANTINED") ? (safetyReason == null ? "extensão de arquivo não permitida" : safetyReason) : null);
      jdbc.update("INSERT INTO messaging.outbox(id, event_key, template_key, recipient_email, payload, dedupe_key) VALUES (?, 'FILE_RECEIVED', 'FILE_RECEIVED', ?, ?::jsonb, ?)",
          UUID.randomUUID(), principal,
          "{\"values\":{\"protocol\":\"" + id + "\",\"municipality\":\"" + municipality + "\",\"status\":\"" + status + "\"}}",
          "file-received:" + id);
    } catch (Exception exception) {
      try { Files.deleteIfExists(stored); } catch (Exception ignored) { }
      throw new IllegalArgumentException("Não foi possível armazenar o upload", exception);
    }
    return new MunicipalUploadResponse(id, municipality, disease, competence, hash, status, supersedes, limit, null);
  }

  @Transactional(readOnly = true)
  public UploadPage page(String municipality, int page, int size, String principal, boolean broadScope) {
    if (page < 0 || size < 1 || size > 60) throw new IllegalArgumentException("page/size inválidos");
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    String filter = municipality == null ? "" : " AND u.municipality_ibge = ?";
    String membership = broadScope ? "" : " AND EXISTS (SELECT 1 FROM municipal.municipality_memberships m WHERE m.user_id = ? AND m.municipality_ibge = u.municipality_ibge AND m.status = 'ACTIVE')";
    Object[] countArgs = broadScope ? (municipality == null ? new Object[]{} : new Object[]{municipality}) : (municipality == null ? new Object[]{actor} : new Object[]{municipality, actor});
    long total = jdbc.queryForObject("SELECT count(*) FROM municipal.uploads u WHERE 1=1" + filter + membership, Long.class, countArgs);
    Object[] rowsArgs = broadScope ? (municipality == null ? new Object[]{size, page * size} : new Object[]{municipality, size, page * size}) : (municipality == null ? new Object[]{actor, size, page * size} : new Object[]{municipality, actor, size, page * size});
    List<MunicipalUploadResponse> items = jdbc.query("SELECT u.id, u.municipality_ibge, u.disease_code, u.competence, u.sha256, u.status, u.supersedes_upload_id, u.effective_limit_bytes FROM municipal.uploads u WHERE 1=1" + filter + membership + " ORDER BY u.received_at DESC LIMIT ? OFFSET ?", this::map, rowsArgs);
    return new UploadPage(items, page, size, total);
  }

  @Transactional(readOnly = true)
  public MunicipalUploadResponse find(UUID id, String principal, boolean broadScope) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    String membership = broadScope ? "" : " AND EXISTS (SELECT 1 FROM municipal.municipality_memberships m WHERE m.user_id = ? AND m.municipality_ibge = u.municipality_ibge AND m.status = 'ACTIVE')";
    return jdbc.queryForObject("SELECT u.id, u.municipality_ibge, u.disease_code, u.competence, u.sha256, u.status, u.supersedes_upload_id, u.effective_limit_bytes FROM municipal.uploads u WHERE u.id = ?" + membership, this::map, broadScope ? new Object[]{id} : new Object[]{id, actor});
  }

  @Transactional
  public MunicipalUploadResponse validate(UUID id, String decision, String reason, String principal) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    String status = switch (decision) { case "ACCEPT" -> "VALID"; case "REJECT" -> "REJECTED"; default -> "QUARANTINED"; };
    int changed = jdbc.update("UPDATE municipal.uploads SET status = ?, validated_at = now(), invalid_reason = ? WHERE id = ? AND status IN ('RECEIVING','VALIDATING','QUARANTINED')", status, "ACCEPT".equals(decision) ? null : reason.trim(), id);
    if (changed != 1) throw new IllegalArgumentException("Upload não está disponível para validação");
    jdbc.update("INSERT INTO municipal.upload_validations(upload_id, validator_version, status, report_json) VALUES (?, 'nss-v1.5', ?, jsonb_build_object('decision', ?, 'reason', ?, 'actor', ?))", id, status, decision, reason.trim(), actor);
    return find(id, principal, true);
  }

  @Transactional(readOnly = true)
  public org.springframework.core.io.Resource download(UUID id) {
    var row = jdbc.queryForObject("SELECT object_key, status FROM municipal.uploads WHERE id = ?", (rs, index) -> new Object[]{rs.getString("object_key"), rs.getString("status")}, id);
    if (!"VALID".equals(row[1])) throw new IllegalArgumentException("Upload não está disponível para download");
    Path path = uploadRoot.resolve((String) row[0]).normalize();
    if (!path.startsWith(uploadRoot) || !Files.isRegularFile(path)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
    return new org.springframework.core.io.FileSystemResource(path);
  }

  private MunicipalUploadResponse map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new MunicipalUploadResponse(rs.getObject("id", UUID.class), rs.getString("municipality_ibge"), rs.getString("disease_code"), rs.getString("competence"), rs.getString("sha256"), rs.getString("status"), rs.getObject("supersedes_upload_id", UUID.class), rs.getLong("effective_limit_bytes"), null);
  }

  public record UploadPage(List<MunicipalUploadResponse> items, int page, int size, long totalElements) {}

  private String hash(MultipartFile file) {
    try (InputStream input = file.getInputStream()) {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] buffer = new byte[8192];
      for (int read; (read = input.read(buffer)) != -1;) digest.update(buffer, 0, read);
      return HexFormat.of().formatHex(digest.digest());
    } catch (Exception exception) { throw new IllegalArgumentException("Não foi possível ler o arquivo", exception); }
  }

  private boolean safeExtension(String name) {
    return name != null && name.matches("(?i).+\\.(csv|xls|xlsx)") && !name.contains("..") && !name.contains("/") && !name.contains("\\\\");
  }
}
