package com.example.nss.veterinary.service;

import com.example.nss.veterinary.entity.ClinicCommand;
import com.example.nss.veterinary.entity.ClinicPage;
import com.example.nss.veterinary.entity.ClinicView;
import com.example.nss.veterinary.exception.ClinicVersionConflictException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class ClinicService {
  private final JdbcTemplate jdbc;

  @Transactional
  public ClinicView create(ClinicCommand command, String principal) {
    UUID id = UUID.randomUUID();
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    jdbc.update("INSERT INTO veterinary.clinics(id, legal_name, public_name, cnpj, cep, street, city_ibge, address_source, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        id, command.name().trim(), command.name().trim(), command.cnpj(), command.postalCode(), command.address(), command.municipalityIbge(), command.source().trim(), actor);
    return find(id);
  }

  @Transactional(readOnly = true)
  public ClinicPage page(int page, int size, String principal) {
    if (page < 0 || size < 1 || size > 60) throw new IllegalArgumentException("page/size inválidos");
    long total = jdbc.queryForObject("SELECT count(*) FROM veterinary.clinics", Long.class);
    List<ClinicView> items = jdbc.query("SELECT id, coalesce(public_name, legal_name) name, city_ibge, status, concat_ws(', ', street, street_number, neighborhood_text) address, version FROM veterinary.clinics ORDER BY created_at DESC LIMIT ? OFFSET ?", this::map, size, page * size);
    return new ClinicPage(items, page, size, total);
  }

  @Transactional(readOnly = true)
  public ClinicView find(UUID id) {
    return jdbc.queryForObject("SELECT id, coalesce(public_name, legal_name) name, city_ibge, status, concat_ws(', ', street, street_number, neighborhood_text) address, version FROM veterinary.clinics WHERE id = ?", this::map, id);
  }

  @Transactional
  public ClinicView changeStatus(UUID id, String status, String reason, String etag) {
    long version;
    try { version = Long.parseLong(etag.replace("\"", "")); }
    catch (RuntimeException e) { throw new ClinicVersionConflictException(); }
    int changed = jdbc.update("UPDATE veterinary.clinics SET status = ?, status_reason = ?, version = version + 1, updated_at = now() WHERE id = ? AND version = ?", status, reason.trim(), id, version);
    if (changed != 1) throw new ClinicVersionConflictException();
    if ("INACTIVE".equals(status)) {
      jdbc.update("UPDATE veterinary.clinic_memberships SET status = 'REVOKED', revoked_at = now() WHERE clinic_id = ? AND status = 'ACTIVE'", id);
    }
    return find(id);
  }

  @Transactional
  public void assignAgent(UUID clinicId, long userId, String reason, String principal) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    int inserted = jdbc.update("INSERT INTO veterinary.clinic_memberships(user_id, clinic_id, status, invited_by, accepted_at) SELECT ?, c.id, 'ACTIVE', ?, now() FROM veterinary.clinics c WHERE c.id = ? AND c.status = 'ACTIVE'", userId, actor, clinicId);
    if (inserted != 1) throw new ClinicVersionConflictException();
  }

  @Transactional
  public void revokeAgent(UUID clinicId, long userId) {
    int changed = jdbc.update("UPDATE veterinary.clinic_memberships SET status = 'REVOKED', revoked_at = now() WHERE clinic_id = ? AND user_id = ? AND status = 'ACTIVE'", clinicId, userId);
    if (changed != 1) throw new ClinicVersionConflictException();
  }

  @Transactional
  public void revokeMember(UUID clinicId, long userId, String principal, boolean broad) {
    if (!broad) {
      Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
      Integer allowed = jdbc.queryForObject("SELECT count(*) FROM veterinary.clinic_memberships WHERE clinic_id=? AND user_id=? AND status='ACTIVE'", Integer.class, clinicId, actor);
      if (allowed == null || allowed != 1) throw new org.springframework.security.access.AccessDeniedException("clínica fora do escopo do gestor");
    }
    revokeAgent(clinicId, userId);
  }

  @Transactional
  public String invite(UUID clinicId, String email, String reason, String principal) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    String token = UUID.randomUUID().toString() + UUID.randomUUID();
    jdbc.update("INSERT INTO veterinary.clinic_invitations(id, clinic_id, email_normalized, token_hash, invited_by, reason, expires_at) SELECT ?, id, lower(?), ?, ?, ?, now() + interval '72 hours' FROM veterinary.clinics WHERE id = ? AND status = 'ACTIVE'", UUID.randomUUID(), email.trim(), sha256(token), actor, reason, clinicId);
    return token;
  }

  @Transactional
  public ClinicView acceptInvitation(String token, String principal) {
    String hash = sha256(token);
    var rows = jdbc.query("SELECT id, clinic_id, invited_by FROM veterinary.clinic_invitations WHERE token_hash = ? AND lower(email_normalized) = lower(?) AND accepted_at IS NULL AND revoked_at IS NULL AND expires_at > now() FOR UPDATE", (rs, row) -> new Object[]{rs.getObject("id", UUID.class), rs.getObject("clinic_id", UUID.class), rs.getLong("invited_by")}, hash, principal);
    if (rows.isEmpty()) throw new org.springframework.security.access.AccessDeniedException("Convite inválido ou expirado");
    Object[] invitation = rows.getFirst();
    Long user = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    jdbc.update("INSERT INTO veterinary.clinic_memberships(user_id, clinic_id, status, invited_by, accepted_at) VALUES (?, ?, 'ACTIVE', ?, now()) ON CONFLICT DO NOTHING", user, invitation[1], invitation[2]);
    jdbc.update("UPDATE veterinary.clinic_invitations SET accepted_at = now() WHERE id = ?", invitation[0]);
    return find((UUID) invitation[1]);
  }

  private String sha256(String value) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
    catch (Exception e) { throw new IllegalStateException("SHA-256 indisponível", e); }
  }

  private ClinicView map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new ClinicView(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("city_ibge"), rs.getString("status"), rs.getString("address"), rs.getLong("version"));
  }
}
