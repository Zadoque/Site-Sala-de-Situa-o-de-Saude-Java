package com.example.nss.user.service;

import com.example.nss.shared.exception.IdempotencyConflictException;
import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.response.UserSummaryResponse;
import com.example.nss.user.entity.User;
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
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IdentityAuthorizationService {
  private final IdentityAuthorizationRepository repository;
  private final UserService users;
  private final StepUpProofService stepUpProofs;
  private final UserMapper mapper;

  @Transactional
  public UserSummaryResponse assignRole(
      long target, String role, String reason, String idempotencyKey, String stepUpProof) {
    User actorUser = authenticatedUser();
    stepUpProofs.requireValid(stepUpProof, actorUser);
    long actor = actorUser.getId();
    String route = "role:assign:" + target;
    authorizeRoleMutation(actor, role);
    if (!"USUARIO_COMUM".equals(normalizeRole(role)) && !repository.hasActiveCommonRole(target))
      throw new AccessDeniedException(
          "O usuário precisa possuir USUARIO_COMUM antes de receber outro papel");
    if (claim(actor, route, idempotencyKey, role + "\u0000" + reason)) return summary(target);
    lockChiefRoleIfNeeded(role);
    lockTarget(target);
    int changed = repository.assignRole(target, actor, normalizeRole(role), reason.trim());
    if (changed != 1) throw new IllegalArgumentException("papel inválido ou já ativo");
    audit(actor, target, "ROLE_ASSIGNED", "ROLE", role, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  @Transactional
  public UserSummaryResponse revokeRole(
      long target, String role, String reason, String idempotencyKey, String stepUpProof) {
    User actorUser = authenticatedUser();
    stepUpProofs.requireValid(stepUpProof, actorUser);
    long actor = actorUser.getId();
    String route = "role:revoke:" + target + ":" + role;
    authorizeRoleMutation(actor, role);
    if (claim(actor, route, idempotencyKey, role + "\u0000" + reason)) return summary(target);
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
  public UserSummaryResponse assignGrant(
      long target, String permission, String reason, UUID clinicId, String idempotencyKey) {
    long actor = authenticatedActor();
    String route = "grant:assign:" + target;
    String normalized = permission.trim().toLowerCase(Locale.ROOT);
    if (!List.of("map.human.view", "map.animal.view").contains(normalized))
      throw new IllegalArgumentException("permissão inválida");
    boolean agent = repository.isActiveAgent(actor);
    boolean administrator = repository.mayRevokeGrant(actor);
    if (!administrator
        && (!agent
            || !"map.animal.view".equals(normalized)
            || clinicId == null
            || !repository.isActiveClinicMember(actor, clinicId)
            || !repository.isActiveClinicMember(target, clinicId)))
      throw new AccessDeniedException(
          "Sem permissão para conceder este grant no escopo solicitado");
    if (claim(actor, route, idempotencyKey, permission + "\u0000" + reason + "\u0000" + clinicId))
      return summary(target);
    lockTarget(target);
    repository.assignGrant(target, actor, normalized, clinicId, reason.trim());
    audit(actor, target, "GRANT_ASSIGNED", "GRANT", normalized, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  @Transactional
  public UserSummaryResponse revokeGrant(
      long target, String permission, String reason, UUID clinicId, String idempotencyKey) {
    long actor = authenticatedActor();
    String route = "grant:revoke:" + target + ":" + permission + ":" + clinicId;
    String normalized = permission.trim().toLowerCase(Locale.ROOT);
    boolean administrator = repository.mayRevokeGrant(actor);
    boolean clinicAgent =
        !administrator
            && "map.animal.view".equals(normalized)
            && clinicId != null
            && repository.isActiveAgent(actor)
            && repository.isActiveClinicMember(actor, clinicId)
            && repository.isActiveClinicMember(target, clinicId);
    if (!administrator && !clinicAgent)
      throw new AccessDeniedException("Sem permissão para revogar grant");
    if (claim(actor, route, idempotencyKey, permission + "\u0000" + reason + "\u0000" + clinicId))
      return summary(target);
    lockTarget(target);
    int changed = repository.revokeGrant(target, actor, normalized, reason.trim(), clinicId);
    if (changed == 0) throw new IllegalArgumentException("grant ativo não encontrado");
    audit(actor, target, "GRANT_REVOKED", "GRANT", permission, reason);
    complete(actor, route, idempotencyKey);
    return summary(target);
  }

  void authorizeRoleMutation(long actor, String role) {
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

  private UserSummaryResponse summary(long id) {
    return mapper.toUserSummaryResponse(repository.summary(id));
  }

  String normalizeRole(String role) {
    return role.trim().toUpperCase(Locale.ROOT);
  }

  private long authenticatedActor() {
    return authenticatedUser().getId();
  }

  private User authenticatedUser() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken) {
      throw new AccessDeniedException("Usuário autenticado obrigatório");
    }
    return users.entityByEmail(authentication.getName());
  }
}
