package com.example.nss.user.service;

import com.example.nss.user.entity.UserAuthorizationSummary;
import com.example.nss.shared.exception.IdempotencyConflictException;
import com.example.nss.user.exception.LastChiefProtectedException;
import com.example.nss.user.repository.IdentityAuthorizationRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IdentityAuthorizationService {
  private final IdentityAuthorizationRepository repository;
  private final UserService users;

  @Transactional
  public UserAuthorizationSummary assignRole(
      long target, String actorEmail, String role, String reason, String idempotencyKey) {
    return assignRole(target, users.entityByEmail(actorEmail).getId(), role, reason, idempotencyKey);
  }

  @Transactional
  public UserAuthorizationSummary assignRole(
      long target, long actor, String role, String reason, String idempotencyKey) {
    String route = "role:assign:" + target;
    if (claim(actor, route, idempotencyKey, role + "\u0000" + reason)) return summary(target);
    authorizeRoleMutation(actor, role);
    lockChiefRoleIfNeeded(role);
    lockTarget(target);
    int changed = repository.assignRole(target, actor, normalizeRole(role), reason.trim());
    if (changed != 1) throw new IllegalArgumentException("papel inválido ou já ativo");
    audit(actor, target, "ROLE_ASSIGNED", "ROLE", role, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  @Transactional
  public UserAuthorizationSummary revokeRole(
      long target, long actor, String role, String reason, String idempotencyKey) {
    String route = "role:revoke:" + target + ":" + role;
    if (claim(actor, route, idempotencyKey, role + "\u0000" + reason)) return summary(target);
    authorizeRoleMutation(actor, role);
    if ("CHEFE_GERAL".equals(normalizeRole(role))) {
      lockChiefRoleIfNeeded(role);
      if (repository.activeChiefCount() <= 1) throw new LastChiefProtectedException();
    }
    lockTarget(target);
    int changed = repository.revokeRole(target, actor, normalizeRole(role), reason.trim());
    if (changed != 1) throw new IllegalArgumentException("papel ativo não encontrado");
    audit(actor, target, "ROLE_REVOKED", "ROLE", role, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  @Transactional
  public UserAuthorizationSummary revokeRole(
      long target, String actorEmail, String role, String reason, String idempotencyKey) {
    return revokeRole(target, users.entityByEmail(actorEmail).getId(), role, reason, idempotencyKey);
  }

  @Transactional
  public UserAuthorizationSummary assignGrant(
      long target,
      long actor,
      String permission,
      String reason,
      UUID clinicId,
      String idempotencyKey) {
    String route = "grant:assign:" + target;
    if (claim(actor, route, idempotencyKey, permission + "\u0000" + reason + "\u0000" + clinicId))
      return summary(target);
    String normalized = permission.trim().toLowerCase(Locale.ROOT);
    if (!List.of("map.human.view", "map.animal.view").contains(normalized))
      throw new IllegalArgumentException("permissão inválida");
    boolean agent = repository.isActiveAgent(actor);
    if (agent
        && (!"map.animal.view".equals(normalized)
            || clinicId == null
            || !repository.isActiveClinicMember(actor, clinicId)
            || !repository.isActiveClinicMember(target, clinicId)))
      throw new AccessDeniedException(
          "Agente só pode conceder map.animal.view dentro de clínica ativa");
    lockTarget(target);
    repository.assignGrant(target, actor, normalized, clinicId, reason.trim());
    audit(actor, target, "GRANT_ASSIGNED", "GRANT", normalized, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  @Transactional
  public UserAuthorizationSummary assignGrant(
      long target,
      String actorEmail,
      String permission,
      String reason,
      UUID clinicId,
      String idempotencyKey) {
    return assignGrant(
        target, users.entityByEmail(actorEmail).getId(), permission, reason, clinicId, idempotencyKey);
  }

  @Transactional
  public UserAuthorizationSummary revokeGrant(
      long target, long actor, String permission, String reason, String idempotencyKey) {
    return revokeGrant(target, actor, permission, reason, null, idempotencyKey);
  }

  @Transactional
  public UserAuthorizationSummary revokeGrant(
      long target,
      String actorEmail,
      String permission,
      String reason,
      UUID clinicId,
      String idempotencyKey) {
    return revokeGrant(
        target, users.entityByEmail(actorEmail).getId(), permission, reason, clinicId, idempotencyKey);
  }

  @Transactional
  public UserAuthorizationSummary revokeGrant(
      long target,
      long actor,
      String permission,
      String reason,
      UUID clinicId,
      String idempotencyKey) {
    String route = "grant:revoke:" + target + ":" + permission + ":" + clinicId;
    if (claim(actor, route, idempotencyKey, permission + "\u0000" + reason + "\u0000" + clinicId))
      return summary(target);
    if (!repository.mayRevokeGrant(actor))
      throw new AccessDeniedException("Sem permissão para revogar grant");
    lockTarget(target);
    int changed =
        repository.revokeGrant(
            target, actor, permission.trim().toLowerCase(Locale.ROOT), reason.trim(), clinicId);
    if (changed == 0) throw new IllegalArgumentException("grant ativo não encontrado");
    audit(actor, target, "GRANT_REVOKED", "GRANT", permission, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  private void authorizeRoleMutation(long actor, String role) {
    if (!repository.mayMutateRoles(actor))
      throw new AccessDeniedException("Sem permissão para alterar papéis");
    if (List.of("CHEFE_GERAL", "ADMINISTRADOR").contains(normalizeRole(role))
        && !repository.isChief(actor))
      throw new AccessDeniedException("Somente Chefe Geral altera papéis administrativos");
  }

  private void lockTarget(long target) {
    if (!repository.lockTarget(target))
      throw new IllegalArgumentException("Usuário não encontrado");
  }

  private void lockChiefRoleIfNeeded(String role) {
    if ("CHEFE_GERAL".equals(normalizeRole(role))) repository.lockChiefRole();
  }

  private boolean claim(long actor, String route, String key, String fingerprint) {
    UUID id;
    try {
      id = UUID.fromString(key);
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("Idempotency-Key deve ser UUID", e);
    }
    String hash;
    try {
      hash =
          HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest(fingerprint.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException("SHA-256 indisponível", e);
    }
    var existing = repository.idempotency(actor, route, id);
    if (existing.isPresent()) {
      var entry = existing.get();
      if (!hash.equals(entry.requestHash()) || !"COMPLETED".equals(entry.status()))
        throw new IdempotencyConflictException();
      return true;
    }
    if (!repository.insertIdempotency(actor, route, id, hash))
      throw new IdempotencyConflictException();
    return false;
  }

  private void complete(long actor, String route, String key) {
    repository.complete(actor, route, UUID.fromString(key));
  }

  private void audit(
      long actor,
      long target,
      String event,
      String resourceType,
      String resourceId,
      String reason) {
    repository.audit(actor, target, event, resourceType, resourceId, reason.trim());
  }

  private UserAuthorizationSummary summary(long id) {
    return repository.summary(id);
  }

  private String normalizeRole(String role) {
    return role.trim().toUpperCase(Locale.ROOT);
  }
}
