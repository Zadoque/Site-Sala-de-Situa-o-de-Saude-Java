package com.example.nss.veterinary.repository;

import com.example.nss.veterinary.entity.ClinicView;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ClinicRepository {
  private final JdbcTemplate jdbc;

  public ClinicRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Long userId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, email);
  }

  public void create(
      UUID id,
      String name,
      String cnpj,
      String cep,
      String address,
      String municipality,
      String source,
      long actor) {
    jdbc.update(
        "INSERT INTO veterinary.clinics(id, legal_name, public_name, cnpj, cep, street, city_ibge, address_source, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        id,
        name,
        name,
        cnpj,
        cep,
        address,
        municipality,
        source,
        actor);
  }

  public long count(long actor, boolean broad) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM veterinary.clinics c WHERE ? OR EXISTS (SELECT 1 FROM veterinary.clinic_memberships m WHERE m.clinic_id=c.id AND m.user_id=? AND m.status='ACTIVE')",
        Long.class,
        broad,
        actor);
  }

  public List<ClinicView> page(long actor, boolean broad, int size, long offset) {
    return jdbc.query(
        "SELECT c.id, coalesce(c.public_name, c.legal_name) name, c.city_ibge, c.status, concat_ws(', ', c.street, c.street_number, c.neighborhood_text) address, c.version FROM veterinary.clinics c WHERE ? OR EXISTS (SELECT 1 FROM veterinary.clinic_memberships m WHERE m.clinic_id=c.id AND m.user_id=? AND m.status='ACTIVE') ORDER BY c.created_at DESC LIMIT ? OFFSET ?",
        this::map,
        broad,
        actor,
        size,
        offset);
  }

  public ClinicView find(UUID id, long actor, boolean broad) {
    return jdbc.queryForObject(
        "SELECT c.id, coalesce(c.public_name, c.legal_name) name, c.city_ibge, c.status, concat_ws(', ', c.street, c.street_number, c.neighborhood_text) address, c.version FROM veterinary.clinics c WHERE c.id = ? AND (? OR EXISTS (SELECT 1 FROM veterinary.clinic_memberships m WHERE m.clinic_id=c.id AND m.user_id=? AND m.status='ACTIVE'))",
        this::map,
        id,
        broad,
        actor);
  }

  public int changeStatus(UUID id, String status, String reason, long version) {
    return jdbc.update(
        "UPDATE veterinary.clinics SET status = ?, status_reason = ?, version = version + 1, updated_at = now() WHERE id = ? AND version = ?",
        status,
        reason,
        id,
        version);
  }

  public void revokeClinicMembers(UUID id) {
    jdbc.update(
        "UPDATE veterinary.clinic_memberships SET status = 'REVOKED', revoked_at = now() WHERE clinic_id = ? AND status = 'ACTIVE'",
        id);
  }

  public int assignAgent(UUID clinicId, long userId, long actor) {
    return jdbc.update(
        "INSERT INTO veterinary.clinic_memberships(user_id, clinic_id, status, invited_by, accepted_at) SELECT ?, c.id, 'ACTIVE', ?, now() FROM veterinary.clinics c WHERE c.id = ? AND c.status = 'ACTIVE'",
        userId,
        actor,
        clinicId);
  }

  public int revokeAgent(UUID clinicId, long userId) {
    return jdbc.update(
        "UPDATE veterinary.clinic_memberships SET status = 'REVOKED', revoked_at = now() WHERE clinic_id = ? AND user_id = ? AND status = 'ACTIVE'",
        clinicId,
        userId);
  }

  public boolean isActiveMember(UUID clinicId, long userId) {
    return jdbc.queryForObject(
            "SELECT count(*) FROM veterinary.clinic_memberships WHERE clinic_id=? AND user_id=? AND status='ACTIVE'",
            Integer.class,
            clinicId,
            userId)
        == 1;
  }

  public boolean isBroadManager(long actor) {
    return jdbc.queryForObject(
        "SELECT EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code IN ('CHEFE_GERAL','ADMINISTRADOR'))",
        Boolean.class,
        actor);
  }

  public int createInvitation(
      UUID id, UUID clinicId, String email, String tokenHash, long actor, String reason) {
    return jdbc.update(
        "INSERT INTO veterinary.clinic_invitations(id, clinic_id, email_normalized, token_hash, invited_by, reason, expires_at) SELECT ?, id, lower(?), ?, ?, ?, now() + interval '72 hours' FROM veterinary.clinics WHERE id = ? AND status = 'ACTIVE'",
        id,
        email,
        tokenHash,
        actor,
        reason,
        clinicId);
  }

  public String clinicName(UUID clinicId) {
    return jdbc.queryForObject(
        "SELECT coalesce(public_name, legal_name) FROM veterinary.clinics WHERE id = ?",
        String.class,
        clinicId);
  }

  public void enqueueInvitation(UUID id, String email, String tokenCiphertext, String clinicName) {
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'CLINIC_INVITATION', 'INVITATION', ?, jsonb_build_object('tokenCiphertext', ?, 'values', jsonb_build_object('organization', ?, 'invitationType', 'representante de clínica veterinária')), ?)",
        UUID.randomUUID(),
        email,
        tokenCiphertext,
        clinicName,
        "clinic-invitation:" + id);
  }

  public ClinicInvitation lockInvitation(String tokenHash, String email) {
    return jdbc
        .query(
            "SELECT i.id, i.clinic_id, i.invited_by FROM veterinary.clinic_invitations i JOIN veterinary.clinics c ON c.id = i.clinic_id AND c.status = 'ACTIVE' WHERE i.token_hash = ? AND lower(i.email_normalized) = lower(?) AND i.accepted_at IS NULL AND i.revoked_at IS NULL AND i.expires_at > now() FOR UPDATE OF i, c",
            (rs, row) ->
                new ClinicInvitation(
                    rs.getObject("id", UUID.class),
                    rs.getObject("clinic_id", UUID.class),
                    rs.getLong("invited_by")),
            tokenHash,
            email)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public boolean claimIdempotency(long actor, String route, UUID key, String fingerprint) {
    return !jdbc.query(
            "INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,expires_at) VALUES (?, ?, ?, ?, 'PROCESSING', now()+interval '24 hours') ON CONFLICT (principal_key,route_key,idempotency_key) DO UPDATE SET request_sha256=EXCLUDED.request_sha256,status='PROCESSING',http_status=NULL,resource_ref=NULL,completed_at=NULL,expires_at=EXCLUDED.expires_at WHERE operational.idempotency_records.expires_at <= now() RETURNING 1",
            (rs, row) -> rs.getInt(1),
            Long.toString(actor),
            route,
            key,
            fingerprint)
        .isEmpty();
  }

  public String completedIdempotencyFingerprint(long actor, String route, UUID key) {
    return jdbc
        .query(
            "SELECT request_sha256 FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=? AND status='COMPLETED'",
            (rs, row) -> rs.getString(1),
            Long.toString(actor),
            route,
            key)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public UUID completedIdempotencyResource(long actor, String route, UUID key) {
    return jdbc
        .query(
            "SELECT resource_ref FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=? AND status='COMPLETED'",
            (rs, row) -> rs.getString(1),
            Long.toString(actor),
            route,
            key)
        .stream()
        .findFirst()
        .map(UUID::fromString)
        .orElse(null);
  }

  public void completeIdempotency(long actor, String route, UUID key, UUID resource) {
    jdbc.update(
        "UPDATE operational.idempotency_records SET status='COMPLETED', http_status=200, resource_ref=?, completed_at=now() WHERE principal_key=? AND route_key=? AND idempotency_key=? AND status='PROCESSING'",
        resource == null ? null : resource.toString(),
        Long.toString(actor),
        route,
        key);
  }

  public void acceptInvitation(ClinicInvitation invitation, long userId) {
    jdbc.update(
        "INSERT INTO veterinary.clinic_memberships(user_id, clinic_id, status, invited_by, accepted_at) VALUES (?, ?, 'ACTIVE', ?, now()) ON CONFLICT DO NOTHING",
        userId,
        invitation.clinicId(),
        invitation.invitedBy());
    jdbc.update(
        "UPDATE veterinary.clinic_invitations SET accepted_at = now() WHERE id = ?",
        invitation.id());
  }

  @SuppressWarnings("PMD.UnusedFormalParameter")
  private ClinicView map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new ClinicView(
        rs.getObject("id", UUID.class),
        rs.getString("name"),
        rs.getString("city_ibge"),
        rs.getString("status"),
        rs.getString("address"),
        rs.getLong("version"));
  }

  public record ClinicInvitation(UUID id, UUID clinicId, long invitedBy) {}
}
