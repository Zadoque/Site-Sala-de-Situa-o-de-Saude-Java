package com.example.nss.user.service;

import com.example.nss.user.entity.UserAuthorizationSummary;
import com.example.nss.user.entity.GrantSummary;
import com.example.nss.user.exception.IdempotencyConflictException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IdentityAuthorizationService {
  private final JdbcTemplate jdbc;

  @Transactional
  public UserAuthorizationSummary assignRole(long target, long actor, String role, String reason, String idempotencyKey) {
    String route = "role:assign:" + target;
    if (claim(actor, route, idempotencyKey, role + "\u0000" + reason)) return summary(target);
    authorizeRoleMutation(actor, role);
    lockTarget(target);
    int changed = jdbc.update("INSERT INTO identity.user_roles(user_id, role_id, assigned_by, reason) SELECT ?, id, ?, ? FROM identity.roles WHERE code = ? AND NOT EXISTS (SELECT 1 FROM identity.user_roles WHERE user_id=? AND role_id=identity.roles.id AND status='ACTIVE')", target, actor, reason.trim(), role.trim().toUpperCase(), target);
    if (changed != 1) throw new IllegalArgumentException("papel inválido ou já ativo");
    audit(actor, target, "ROLE_ASSIGNED", "ROLE", role, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  @Transactional
  public UserAuthorizationSummary revokeRole(long target, long actor, String role, String reason, String idempotencyKey) {
    String route = "role:revoke:" + target + ":" + role;
    if (claim(actor, route, idempotencyKey, role + "\u0000" + reason)) return summary(target);
    authorizeRoleMutation(actor, role);
    lockTarget(target);
    int changed = jdbc.update("UPDATE identity.user_roles ur SET status='REVOKED', revoked_at=now(), revoked_by=?, reason=? FROM identity.roles r WHERE ur.role_id=r.id AND ur.user_id=? AND r.code=? AND ur.status='ACTIVE'", actor, reason.trim(), target, role.trim().toUpperCase());
    if (changed != 1) throw new IllegalArgumentException("papel ativo não encontrado");
    audit(actor, target, "ROLE_REVOKED", "ROLE", role, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  @Transactional
  public UserAuthorizationSummary assignGrant(long target, long actor, String permission, String reason, UUID clinicId, String idempotencyKey) {
    String route = "grant:assign:" + target;
    if (claim(actor, route, idempotencyKey, permission + "\u0000" + reason + "\u0000" + clinicId)) return summary(target);
    String normalized = permission.trim().toLowerCase();
    if (!List.of("map.human.view", "map.animal.view").contains(normalized)) throw new IllegalArgumentException("permissão inválida");
    boolean agent = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code='AGENTE_EPIDEMIOLOGICO')", Boolean.class, actor);
    if (agent && (!"map.animal.view".equals(normalized) || clinicId == null
        || !jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM veterinary.clinic_memberships WHERE user_id=? AND clinic_id=? AND status='ACTIVE')", Boolean.class, actor, clinicId)
        || !jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM veterinary.clinic_memberships WHERE user_id=? AND clinic_id=? AND status='ACTIVE')", Boolean.class, target, clinicId))) {
      throw new AccessDeniedException("Agente só pode conceder map.animal.view dentro de clínica ativa");
    }
    if (clinicId == null && agent) throw new AccessDeniedException("Grant animal exige clínica");
    lockTarget(target);
    jdbc.update("INSERT INTO identity.user_grants(user_id, permission_code, scope_type, scope_id, granted_by, reason) VALUES (?, ?, ?, ?, ?, ?)", target, normalized, clinicId == null ? null : "CLINIC", clinicId == null ? null : clinicId.toString(), actor, reason.trim());
    audit(actor, target, "GRANT_ASSIGNED", "GRANT", normalized, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  @Transactional
  public UserAuthorizationSummary revokeGrant(long target, long actor, String permission, String reason, String idempotencyKey) {
    return revokeGrant(target, actor, permission, reason, null, idempotencyKey);
  }

  @Transactional
  public UserAuthorizationSummary revokeGrant(long target, long actor, String permission, String reason, UUID clinicId, String idempotencyKey) {
    String route = "grant:revoke:" + target + ":" + permission + ":" + clinicId;
    if (claim(actor, route, idempotencyKey, permission + "\u0000" + reason + "\u0000" + clinicId)) return summary(target);
    if (!jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM public.users WHERE id=? AND account_type='ADMIN') OR EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code IN ('CHEFE_GERAL','ADMINISTRADOR'))", Boolean.class, actor, actor)) throw new AccessDeniedException("Sem permissão para revogar grant");
    lockTarget(target);
    int changed = jdbc.update("UPDATE identity.user_grants SET status='REVOKED', revoked_at=now(), revoked_by=?, reason=? WHERE user_id=? AND permission_code=? AND status='ACTIVE' AND ((CAST(? AS text) IS NULL AND scope_id IS NULL) OR (scope_type='CLINIC' AND scope_id=?))", actor, reason.trim(), target, permission.trim().toLowerCase(), clinicId == null ? null : clinicId.toString(), clinicId == null ? null : clinicId.toString());
    if (changed == 0) throw new IllegalArgumentException("grant ativo não encontrado");
    audit(actor, target, "GRANT_REVOKED", "GRANT", permission, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  private void authorizeRoleMutation(long actor, String role) {
    if (!jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM public.users WHERE id=? AND account_type='ADMIN') OR EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code IN ('CHEFE_GERAL','ADMINISTRADOR'))", Boolean.class, actor, actor)) throw new AccessDeniedException("Sem permissão para alterar papéis");
    if (List.of("CHEFE_GERAL", "ADMINISTRADOR").contains(role.trim().toUpperCase()) && !jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code='CHEFE_GERAL')", Boolean.class, actor)) throw new AccessDeniedException("Somente Chefe Geral altera papéis administrativos");
  }

  private void lockTarget(long target) {
    if (jdbc.query("SELECT id FROM public.users WHERE id=? FOR UPDATE", (rs, row) -> rs.getLong(1), target).isEmpty()) {
      throw new IllegalArgumentException("Usuário não encontrado");
    }
  }

  private boolean claim(long actor, String route, String key, String fingerprint) {
    UUID id; try { id = UUID.fromString(key); } catch (RuntimeException e) { throw new IllegalArgumentException("Idempotency-Key deve ser UUID"); }
    String hash;
    try {
      hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(fingerprint.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException("SHA-256 indisponível", e);
    }
    List<String> existing = jdbc.query("SELECT request_sha256, status FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=?", (rs, row) -> rs.getString("request_sha256") + "\u0000" + rs.getString("status"), Long.toString(actor), route, id);
    if (!existing.isEmpty()) {
      String[] value = existing.getFirst().split("\u0000", -1);
      if (!hash.equals(value[0]) || !"COMPLETED".equals(value[1])) throw new IdempotencyConflictException();
      return true;
    }
    if (jdbc.update("INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,expires_at) VALUES (?,?,?,?, 'PROCESSING',now()+interval '24 hours') ON CONFLICT DO NOTHING", Long.toString(actor), route, id, hash) != 1) throw new IdempotencyConflictException();
    return false;
  }

  private void complete(long actor, String route, String key) {
    jdbc.update("UPDATE operational.idempotency_records SET status='COMPLETED', http_status=200, completed_at=now() WHERE principal_key=? AND route_key=? AND idempotency_key=?", Long.toString(actor), route, UUID.fromString(key));
  }

  private void audit(long actor, long target, String event, String resourceType, String resourceId, String reason) {
    jdbc.update("INSERT INTO audit.user_activity_events(actor_user_id,target_user_id,event_code,result,resource_type,resource_id,metadata) VALUES (?,?,?,'SUCCESS',?,?,jsonb_build_object('reason',?))", actor, target, event, resourceType, resourceId, reason.trim());
  }

  private UserAuthorizationSummary summary(long id) {
    var user = jdbc.queryForObject("SELECT id,nome,email,account_version,ativo FROM public.users WHERE id=?", (rs,n)->new Object[]{rs.getLong(1),rs.getString(2),rs.getString(3),rs.getLong(4),rs.getBoolean(5)}, id);
    if (user == null) throw new IllegalArgumentException("Usuário não encontrado");
    List<String> roles = jdbc.query("SELECT r.code FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' ORDER BY r.code", (rs,n)->rs.getString(1), id);
    List<String> grants = jdbc.query("SELECT permission_code FROM identity.user_grants WHERE user_id=? AND status='ACTIVE' ORDER BY permission_code", (rs,n)->rs.getString(1), id);
    List<GrantSummary> grantDetails = jdbc.query("SELECT permission_code, scope_type, scope_id FROM identity.user_grants WHERE user_id=? AND status='ACTIVE' ORDER BY permission_code, scope_id NULLS FIRST", (rs,n) -> new GrantSummary(rs.getString(1), rs.getString(2), rs.getString(3)), id);
    return new UserAuthorizationSummary((Long)user[0], (String)user[1], (String)user[2], roles, grants, (Long)user[3], (Boolean)user[4], grantDetails);
  }
}
