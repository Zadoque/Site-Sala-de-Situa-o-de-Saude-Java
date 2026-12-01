package com.example.nss.veterinary.service;

import com.example.nss.shared.service.OutboxPayloadCrypto;
import com.example.nss.shared.security.token.TokenGenerator;
import com.example.nss.veterinary.entity.ClinicCommand;
import com.example.nss.veterinary.entity.ClinicPage;
import com.example.nss.veterinary.entity.ClinicView;
import com.example.nss.veterinary.exception.ClinicVersionConflictException;
import com.example.nss.veterinary.repository.ClinicRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClinicService {
  private final ClinicRepository repository;
  private final TokenGenerator tokenGenerator;

  @Value("${nss.outbox.payload-secret}")
  private String outboxPayloadSecret;

  @Transactional
  public ClinicView create(ClinicCommand command, String principal) {
    UUID id = UUID.randomUUID();
    Long actor = repository.userId(principal);
    repository.create(
        id,
        command.name().trim(),
        command.cnpj(),
        command.postalCode(),
        command.address(),
        command.municipalityIbge(),
        command.source().trim(),
        actor);
    return find(id);
  }

  @Transactional(readOnly = true)
  public ClinicPage page(int page, int size, String principal) {
    if (page < 0 || size < 1 || size > 60)
      throw new IllegalArgumentException("page/size inválidos");
    long total = repository.count();
    List<ClinicView> items = repository.page(size, page * size);
    return new ClinicPage(items, page, size, total);
  }

  @Transactional(readOnly = true)
  public ClinicView find(UUID id) {
    return repository.find(id);
  }

  @Transactional
  public ClinicView changeStatus(UUID id, String status, String reason, String etag) {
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
    return find(id);
  }

  @Transactional
  public void assignAgent(UUID clinicId, long userId, String reason, String principal) {
    Long actor = repository.userId(principal);
    int inserted = repository.assignAgent(clinicId, userId, actor);
    if (inserted != 1) throw new ClinicVersionConflictException();
  }

  @Transactional
  public void revokeAgent(UUID clinicId, long userId) {
    int changed = repository.revokeAgent(clinicId, userId);
    if (changed != 1) throw new ClinicVersionConflictException();
  }

  @Transactional
  public void revokeMember(UUID clinicId, long userId, String principal, boolean broad) {
    if (!broad) {
      Long actor = repository.userId(principal);
      if (!repository.isActiveMember(clinicId, actor))
        throw new org.springframework.security.access.AccessDeniedException(
            "clínica fora do escopo do gestor");
    }
    revokeAgent(clinicId, userId);
  }

  @Transactional
  public void invite(UUID clinicId, String email, String reason, String principal) {
    Long actor = repository.userId(principal);
    boolean broad = repository.isBroadManager(actor);
    boolean member = repository.isActiveMember(clinicId, actor);
    if (!broad && !member)
      throw new org.springframework.security.access.AccessDeniedException(
          "Gestor sem vínculo ativo com a clínica");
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
  }

  @Transactional
  public ClinicView acceptInvitation(String token, String principal) {
    String hash = sha256(token);
    var invitation = repository.lockInvitation(hash, principal);
    if (invitation == null)
      throw new org.springframework.security.access.AccessDeniedException(
          "Convite inválido ou expirado");
    Long user = repository.userId(principal);
    repository.acceptInvitation(invitation, user);
    return find(invitation.clinicId());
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
