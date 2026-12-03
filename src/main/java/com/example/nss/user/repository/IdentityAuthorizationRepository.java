package com.example.nss.user.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class IdentityAuthorizationRepository {
  private final JdbcTemplate jdbc;

  public IdentityAuthorizationRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public boolean mayMutateRoles(long actor) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code IN ('CHEFE_GERAL','ADMINISTRADOR'))",
            Boolean.class,
            actor));
  }

  public boolean hasActiveCommonRole(long target) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code='USUARIO_COMUM')",
            Boolean.class,
            target));
  }

  public int assignConfiguredBootstrapAdministrator(long userId) {
    return jdbc.update(
        "INSERT INTO identity.user_roles(user_id, role_id, reason) SELECT ?, r.id, 'Explicit bootstrap configuration' FROM identity.roles r WHERE r.code='ADMINISTRADOR' AND NOT EXISTS (SELECT 1 FROM identity.user_roles ur WHERE ur.user_id=? AND ur.role_id=r.id)",
        userId,
        userId);
  }

  public boolean isChief(long actor) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code='CHEFE_GERAL')",
            Boolean.class,
            actor));
  }

  public void lockChiefRole() {
    jdbc.queryForObject(
        "SELECT id FROM identity.roles WHERE code='CHEFE_GERAL' FOR UPDATE", Long.class);
  }

  public long activeChiefCount() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE r.code='CHEFE_GERAL' AND ur.status='ACTIVE'",
        Long.class);
  }

  public boolean lockTarget(long target) {
    return !jdbc.query(
            "SELECT id FROM public.users WHERE id=? FOR UPDATE", (rs, row) -> rs.getLong(1), target)
        .isEmpty();
  }

  public int assignRole(long target, long actor, String role, String reason) {
    return jdbc.update(
        "INSERT INTO identity.user_roles(user_id, role_id, assigned_by, reason) SELECT ?, id, ?, ? FROM identity.roles WHERE code = ? AND NOT EXISTS (SELECT 1 FROM identity.user_roles WHERE user_id=? AND role_id=identity.roles.id AND status='ACTIVE')",
        target,
        actor,
        reason,
        role,
        target);
  }

  public int revokeRole(long target, long actor, String role, String reason) {
    return jdbc.update(
        "UPDATE identity.user_roles ur SET status='REVOKED', revoked_at=now(), revoked_by=?, reason=? FROM identity.roles r WHERE ur.role_id=r.id AND ur.user_id=? AND r.code=? AND ur.status='ACTIVE'",
        actor,
        reason,
        target,
        role);
  }

  public boolean isActiveAgent(long actor) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code='AGENTE_EPIDEMIOLOGICO')",
            Boolean.class,
            actor));
  }

  public boolean isActiveClinicMember(long user, UUID clinic) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM veterinary.clinic_memberships WHERE user_id=? AND clinic_id=? AND status='ACTIVE')",
            Boolean.class,
            user,
            clinic));
  }

  public void assignGrant(
      long target, long actor, String permission, UUID clinicId, String reason) {
    jdbc.update(
        "INSERT INTO identity.user_grants(user_id, permission_code, scope_type, scope_id, granted_by, reason) VALUES (?, ?, ?, ?, ?, ?)",
        target,
        permission,
        clinicId == null ? null : "CLINIC",
        clinicId == null ? null : clinicId.toString(),
        actor,
        reason);
  }

  public boolean mayRevokeGrant(long actor) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code IN ('CHEFE_GERAL','ADMINISTRADOR'))",
            Boolean.class,
            actor));
  }

  public int revokeGrant(long target, long actor, String permission, String reason, UUID clinicId) {
    return jdbc.update(
        "UPDATE identity.user_grants SET status='REVOKED', revoked_at=now(), revoked_by=?, reason=? WHERE user_id=? AND permission_code=? AND status='ACTIVE' AND ((CAST(? AS text) IS NULL AND scope_id IS NULL) OR (scope_type='CLINIC' AND scope_id=?))",
        actor,
        reason,
        target,
        permission,
        clinicId == null ? null : clinicId.toString(),
        clinicId == null ? null : clinicId.toString());
  }

  public Optional<IdempotencyEntry> idempotency(long actor, String route, UUID key) {
    return jdbc
        .query(
            "SELECT request_sha256, status FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=?",
            (rs, row) ->
                new IdempotencyEntry(rs.getString("request_sha256"), rs.getString("status")),
            Long.toString(actor),
            route,
            key)
        .stream()
        .findFirst();
  }

  public boolean insertIdempotency(long actor, String route, UUID key, String hash) {
    return jdbc.update(
            "INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,expires_at) VALUES (?,?,?,?, 'PROCESSING',now()+interval '24 hours') ON CONFLICT DO NOTHING",
            Long.toString(actor),
            route,
            key,
            hash)
        == 1;
  }

  public void complete(long actor, String route, UUID key) {
    jdbc.update(
        "UPDATE operational.idempotency_records SET status='COMPLETED', http_status=200, completed_at=now() WHERE principal_key=? AND route_key=? AND idempotency_key=?",
        Long.toString(actor),
        route,
        key);
  }

  public void audit(
      long actor,
      long target,
      String event,
      String resourceType,
      String resourceId,
      String reason) {
    jdbc.update(
        "INSERT INTO audit.user_activity_events(actor_user_id,target_user_id,event_code,result,resource_type,resource_id,metadata) VALUES (?,?,?,'SUCCESS',?,?,jsonb_build_object('reason',?))",
        actor,
        target,
        event,
        resourceType,
        resourceId,
        reason);
  }

  public AuthorizationSummary summary(long id) {
    UserAuthorizationRow user =
        jdbc.queryForObject(
            "SELECT id,nome,email,account_version,ativo FROM public.users WHERE id=?",
            (rs, row) ->
                new UserAuthorizationRow(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getLong(4),
                    rs.getBoolean(5)),
            id);
    List<String> roles =
        jdbc.query(
            "SELECT r.code FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' ORDER BY r.code",
            (rs, row) -> rs.getString(1),
            id);
    List<String> grants =
        jdbc.query(
            "SELECT permission_code FROM identity.user_grants WHERE user_id=? AND status='ACTIVE' ORDER BY permission_code",
            (rs, row) -> rs.getString(1),
            id);
    List<GrantSummaryProjection> grantDetails =
        jdbc.query(
            "SELECT permission_code, scope_type, scope_id FROM identity.user_grants WHERE user_id=? AND status='ACTIVE' ORDER BY permission_code, scope_id NULLS FIRST",
            (rs, row) ->
                new GrantSummaryProjection(rs.getString(1), rs.getString(2), rs.getString(3)),
            id);
    return new AuthorizationSummary(
        user.id(),
        user.name(),
        user.email(),
        roles,
        grants,
        user.accountVersion(),
        user.enabled(),
        grantDetails);
  }

  public record IdempotencyEntry(String requestHash, String status) {}

  public record AuthorizationSummary(
      Long id,
      String displayName,
      String email,
      List<String> roles,
      List<String> permissions,
      Long accountVersion,
      boolean active,
      List<GrantSummaryProjection> grants) {}

  public record GrantSummaryProjection(String permission, String scopeType, String clinicId) {}

  private record UserAuthorizationRow(
      long id, String name, String email, long accountVersion, boolean enabled) {}
}
