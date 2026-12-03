package com.example.nss.veterinary.service;

import com.example.nss.shared.security.token.TokenGenerator;
import com.example.nss.shared.service.OutboxPayloadCrypto;
import com.example.nss.veterinary.dto.mapper.ClinicMapper;
import com.example.nss.veterinary.dto.request.ClinicCreateRequest;
import com.example.nss.veterinary.dto.response.ClinicPageResponse;
import com.example.nss.veterinary.dto.response.ClinicResponse;
import com.example.nss.veterinary.entity.ClinicPage;
import com.example.nss.veterinary.entity.ClinicView;
import com.example.nss.veterinary.exception.ClinicVersionConflictException;
import com.example.nss.veterinary.repository.ClinicRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClinicService {
  private final ClinicRepository repository;
  private final TokenGenerator tokenGenerator;
  private final ClinicMapper mapper;

  @Value("${nss.outbox.payload-secret}")
  private String outboxPayloadSecret;

  @Transactional
  public ClinicResponse create(ClinicCreateRequest input) {
    Authentication authentication =
        requireRole("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_AGENTE_EPIDEMIOLOGICO");
    UUID id = UUID.randomUUID();
    Long actor = repository.userId(authentication.getName());
    repository.create(
        id,
        input.name().trim(),
        input.cnpj(),
        input.postalCode(),
        input.address(),
        input.municipalityIbge(),
        input.source().trim(),
        actor);
    return mapper.toResponse(repository.find(id, actor, true));
  }

  @Transactional(readOnly = true)
  public ClinicPageResponse page(int page, int size) {
    if (page < 0 || size < 1 || size > 60)
      throw new IllegalArgumentException("page/size inválidos");
    Authentication authentication =
        requireRole(
            "ROLE_ADMINISTRADOR",
            "ROLE_CHEFE_GERAL",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_REPRESENTANTE_CLINICA");
    Long actor = repository.userId(authentication.getName());
    boolean broad =
        hasRole(
            authentication, "ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_AGENTE_EPIDEMIOLOGICO");
    long total = repository.count(actor, broad);
    List<ClinicView> items = repository.page(actor, broad, size, (long) page * size);
    return mapper.toPageResponse(new ClinicPage(items, page, size, total));
  }

  @Transactional(readOnly = true)
  public ClinicResponse find(UUID id) {
    Authentication authentication =
        requireRole(
            "ROLE_ADMINISTRADOR",
            "ROLE_CHEFE_GERAL",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_REPRESENTANTE_CLINICA");
    long actor = repository.userId(authentication.getName());
    boolean broad =
        hasRole(
            authentication, "ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_AGENTE_EPIDEMIOLOGICO");
    if (!broad && !repository.isActiveMember(id, actor))
      throw new org.springframework.security.access.AccessDeniedException(
          "Clínica fora do escopo do usuário");
    return mapper.toResponse(repository.find(id, actor, broad));
  }

  @Transactional
  public ClinicResponse changeStatus(UUID id, String status, String reason, String etag) {
    Authentication authentication = requireRole("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL");
    long version;
    try {
      version = Long.parseLong(etag.replace("\"", ""));
    } catch (RuntimeException e) {
      throw new ClinicVersionConflictException(e);
    }
    int changed = repository.changeStatus(id, status, reason.trim(), version);
    if (changed != 1) throw new ClinicVersionConflictException();
    if ("INACTIVE".equals(status)) {
      repository.revokeClinicMembers(id);
    }
    long actor = repository.userId(authentication.getName());
    return mapper.toResponse(repository.find(id, actor, true));
  }

  @Transactional
  public void assignAgent(UUID clinicId, long userId, String reason) {
    Authentication authentication = requireRole("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL");
    Long actor = repository.userId(authentication.getName());
    int inserted = repository.assignAgent(clinicId, userId, actor);
    if (inserted != 1) throw new ClinicVersionConflictException();
  }

  @Transactional
  public void revokeAgent(UUID clinicId, long userId) {
    requireRole("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL");
    int changed = repository.revokeAgent(clinicId, userId);
    if (changed != 1) throw new ClinicVersionConflictException();
  }

  @Transactional
  public void revokeMember(UUID clinicId, long userId) {
    Authentication authentication =
        requireRole("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_AGENTE_EPIDEMIOLOGICO");
    boolean broad = hasRole(authentication, "ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL");
    if (!broad) {
      Long actor = repository.userId(authentication.getName());
      if (!repository.isActiveMember(clinicId, actor))
        throw new org.springframework.security.access.AccessDeniedException(
            "clínica fora do escopo do gestor");
    }
    int changed = repository.revokeAgent(clinicId, userId);
    if (changed != 1) throw new ClinicVersionConflictException();
  }

  @Transactional
  public void invite(UUID clinicId, String email, String reason, String idempotencyKey) {
    Authentication authentication =
        requireRole("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_AGENTE_EPIDEMIOLOGICO");
    Long actor = repository.userId(authentication.getName());
    boolean broad = repository.isBroadManager(actor);
    boolean member = repository.isActiveMember(clinicId, actor);
    if (!broad && !member)
      throw new org.springframework.security.access.AccessDeniedException(
          "Gestor sem vínculo ativo com a clínica");
    UUID key;
    try {
      key = UUID.fromString(idempotencyKey);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("Idempotency-Key deve ser UUID", exception);
    }
    String route = "POST:/api/v1/clinics/" + clinicId + "/invitations";
    String normalizedEmail = email.trim().toLowerCase(java.util.Locale.ROOT);
    String fingerprint =
        sha256(
            String.join(
                "\u0000",
                clinicId.toString(),
                normalizedEmail,
                reason == null ? "" : reason.trim()));
    if (!repository.claimIdempotency(actor, route, key, fingerprint)) {
      if (fingerprint.equals(repository.completedIdempotencyFingerprint(actor, route, key))) return;
      throw new com.example.nss.shared.exception.IdempotencyConflictException();
    }
    byte[] tokenBytes = new byte[32];
    tokenGenerator.nextBytes(tokenBytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    UUID invitationId = UUID.randomUUID();
    int created =
        repository.createInvitation(
            invitationId, clinicId, email.trim(), sha256(token), actor, reason);
    if (created != 1) throw new ClinicVersionConflictException();
    String clinicName = repository.clinicName(clinicId);
    repository.enqueueInvitation(
        invitationId,
        email.trim(),
        OutboxPayloadCrypto.encrypt(outboxPayloadSecret, token),
        clinicName);
    repository.completeIdempotency(actor, route, key, null);
  }

  @Transactional
  public ClinicResponse acceptInvitation(String token, String idempotencyKey) {
    Authentication authentication = requireAuthenticated();
    String principal = authentication.getName();
    String hash = sha256(token);
    UUID key;
    try {
      key = UUID.fromString(idempotencyKey);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("Idempotency-Key deve ser UUID", exception);
    }
    Long user = repository.userId(principal);
    String route = "POST:/api/v1/clinics/invitations/accept";
    if (!repository.claimIdempotency(user, route, key, hash)) {
      String previous = repository.completedIdempotencyFingerprint(user, route, key);
      if (hash.equals(previous)) {
        UUID replayClinic = repository.completedIdempotencyResource(user, route, key);
        if (replayClinic != null)
          return mapper.toResponse(repository.find(replayClinic, user, false));
      }
      throw new com.example.nss.shared.exception.IdempotencyConflictException();
    }
    var invitation = repository.lockInvitation(hash, principal);
    if (invitation == null)
      throw new org.springframework.security.access.AccessDeniedException(
          "Convite inválido ou expirado");
    repository.acceptInvitation(invitation, user);
    repository.completeIdempotency(user, route, key, invitation.clinicId());
    return mapper.toResponse(repository.find(invitation.clinicId(), user, false));
  }

  private Authentication requireRole(String... roles) {
    Authentication authentication = requireAuthenticated();
    if (!hasRole(authentication, roles))
      throw new org.springframework.security.access.AccessDeniedException(
          "Papel veterinário obrigatório");
    return authentication;
  }

  private Authentication requireAuthenticated() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken)
      throw new org.springframework.security.access.AccessDeniedException(
          "Autenticação obrigatória");
    return authentication;
  }

  private boolean hasRole(Authentication authentication, String... roles) {
    Set<String> required = Set.of(roles);
    return authentication.getAuthorities().stream()
        .anyMatch(a -> required.contains(a.getAuthority()));
  }

  private String sha256(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException("SHA-256 indisponível", e);
    }
  }
}
