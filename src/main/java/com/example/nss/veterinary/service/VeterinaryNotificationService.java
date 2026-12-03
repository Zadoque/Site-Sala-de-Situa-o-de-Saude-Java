package com.example.nss.veterinary.service;

import com.example.nss.shared.exception.ServiceFailure;
import com.example.nss.veterinary.dto.mapper.VetNotificationMapper;
import com.example.nss.veterinary.dto.request.VetCorrectionRequest;
import com.example.nss.veterinary.dto.request.VetNotificationRequest;
import com.example.nss.veterinary.dto.request.VeterinaryReviewRequest;
import com.example.nss.veterinary.dto.response.VetNotificationPageResponse;
import com.example.nss.veterinary.dto.response.VetNotificationResponse;
import com.example.nss.veterinary.repository.ExistingVetNotification;
import com.example.nss.veterinary.repository.VetNotificationRow;
import com.example.nss.veterinary.repository.VeterinaryNotificationRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VeterinaryNotificationService {
  private final VeterinaryNotificationRepository repository;
  private final VetNotificationMapper mapper;

  @Transactional
  public VetNotificationResponse submit(VetNotificationRequest input, String idempotencyKey) {
    Authentication authentication = requireRole("ROLE_ADMINISTRADOR", "ROLE_REPRESENTANTE_CLINICA");
    String principal = authentication.getName();
    int ageBand = validatedAgeBand(input);
    UUID sourceEvent = UUID.fromString(idempotencyKey);
    Long actor = repository.userId(principal);
    if (!repository.hasActiveClinic(input.clinicId(), actor))
      throw new org.springframework.security.access.AccessDeniedException(
          "Vínculo clínico ativo necessário");
    String route = "notification:submit";
    String fingerprint = sha256(input.toString());
    String completedFingerprint = repository.completedReviewFingerprint(actor, route, sourceEvent);
    if (completedFingerprint != null) {
      if (!completedFingerprint.equals(fingerprint)) throw submissionConflict();
      UUID completedId = repository.completedCorrection(actor, route, sourceEvent);
      return mapper.toResponse(repository.find(completedId));
    }
    if (!repository.claimCorrection(actor, route, sourceEvent, fingerprint))
      throw submissionConflict();
    ExistingVetNotification value = repository.findBySourceEvent(sourceEvent);
    if (value != null) {
      if (value.submittedBy() != actor || !matches(value, input, ageBand))
        throw submissionConflict();
      return mapper.toResponse(value.row());
    }
    UUID id = UUID.randomUUID();
    String territory =
        input.residenceMunicipalityIbge() == null
            ? "UNKNOWN_TERRITORY"
            : "ANIMAL_RESIDENCE_VERIFIED";
    repository.insertSubmission(id, input, actor, ageBand, territory, sourceEvent);
    repository.insertSubmitEvent(id, actor);
    repository.enqueueReceipt(id, principal, input.clinicId(), protocol(id));
    repository.completeCorrection(actor, route, sourceEvent, id);
    return mapper.toResponse(
        new VetNotificationRow(id, input.clinicId(), "SUBMITTED", java.time.Instant.now(), 0));
  }

  private ServiceFailure submissionConflict() {
    return new ServiceFailure(
        ServiceFailure.Kind.STATE_CONFLICT, "Idempotency-Key reutilizado com conteúdo diferente");
  }

  @Transactional(readOnly = true)
  public VetNotificationPageResponse page(UUID clinicId, int page, int size) {
    Authentication authentication =
        requireRole(
            "ROLE_ADMINISTRADOR",
            "ROLE_CHEFE_GERAL",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_REPRESENTANTE_CLINICA");
    String principal = authentication.getName();
    boolean broadScope =
        hasRole(
            authentication, "ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_AGENTE_EPIDEMIOLOGICO");
    if (page < 0 || size < 1 || size > 60)
      throw new IllegalArgumentException("page/size inválidos");
    Long actor = repository.userId(principal);
    if (!broadScope && !repository.isActiveMember(clinicId, actor)) {
      throw new org.springframework.security.access.AccessDeniedException(
          "Vínculo clínico ativo necessário");
    }
    long total = repository.count(clinicId, actor, broadScope);
    List<VetNotificationResponse> items =
        repository.page(clinicId, actor, broadScope, size, (long) page * size).stream()
            .map(mapper::toResponse)
            .toList();
    int totalPages = (int) Math.ceil(total / (double) size);
    return new VetNotificationPageResponse(
        items, page, size, total, totalPages, (long) page + 1 < totalPages);
  }

  @Transactional
  public VetNotificationResponse correct(
      UUID notificationId, VetCorrectionRequest input, String idempotencyKey) {
    Authentication authentication =
        requireRole("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_REPRESENTANTE_CLINICA");
    String principal = authentication.getName();
    Long actor = repository.userId(principal);
    UUID key;
    try {
      key = UUID.fromString(idempotencyKey);
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("Idempotency-Key deve ser UUID", e);
    }
    UUID original = repository.lockNotificationClinic(notificationId);
    if (!repository.isActiveMember(original, actor))
      throw new org.springframework.security.access.AccessDeniedException(
          "Vínculo clínico ativo necessário");
    String route = "notification:correct:" + notificationId;
    UUID completed = repository.completedCorrection(actor, route, key);
    if (completed != null) return mapper.toResponse(repository.find(completed));
    if (!repository.claimCorrection(
        actor,
        route,
        key,
        sha256(input.kind() + "\u0000" + input.reason() + "\u0000" + notificationId)))
      throw new IllegalArgumentException("Idempotency-Key já utilizado");
    if ("CANCELLATION".equals(input.kind())) {
      repository.cancel(notificationId);
      repository.insertCorrectionEvent(notificationId, actor, "CANCEL", input.reason());
      complete(actor, route, key, notificationId);
      return mapper.toResponse(repository.find(notificationId));
    }
    if (!"RECTIFICATION".equals(input.kind()) || input.correctedData() == null)
      throw new IllegalArgumentException("Retificação exige correctedData");
    VetNotificationRequest corrected = input.correctedData();
    if (!original.equals(corrected.clinicId())) {
      throw new ServiceFailure(
          ServiceFailure.Kind.CONTENT_INVALID, "A retificação deve manter a clínica");
    }
    UUID id = UUID.randomUUID();
    String territory =
        corrected.residenceMunicipalityIbge() == null
            ? "UNKNOWN_TERRITORY"
            : "ANIMAL_RESIDENCE_VERIFIED";
    repository.insertRectification(
        id, original, actor, notificationId, corrected, validatedAgeBand(corrected), territory);
    repository.supersede(notificationId);
    repository.insertCorrectionEvent(id, actor, "RECTIFY", input.reason());
    complete(actor, route, key, id);
    return mapper.toResponse(repository.find(id));
  }

  @Transactional
  public VetNotificationResponse review(
      UUID id, VeterinaryReviewRequest input, String idempotencyKey) {
    Authentication authentication = requireRole("ROLE_CHEFE_GERAL", "ROLE_AGENTE_EPIDEMIOLOGICO");
    long actor = repository.userId(authentication.getName());
    UUID key = UUID.fromString(idempotencyKey);
    UUID clinic;
    try {
      clinic = repository.lockNotificationClinic(id);
    } catch (EmptyResultDataAccessException exception) {
      throw new ServiceFailure(
          ServiceFailure.Kind.MISSING_RESOURCE, "Notificação não encontrada", exception);
    }
    if (!hasRole(authentication, "ROLE_CHEFE_GERAL")
        && !repository.hasActiveClinic(clinic, actor)) {
      throw new org.springframework.security.access.AccessDeniedException(
          "Clínica fora do escopo do agente");
    }

    String reason = input.reason().trim();
    String decision =
        switch (input.decision()) {
          case "VALIDATE" -> "VALIDATED";
          case "REJECT" -> "REJECTED";
          default -> throw new IllegalArgumentException("Decisão veterinária inválida");
        };
    String route = "notification:review:" + id;
    String fingerprint =
        sha256(input.decision() + "\u0000" + input.expectedVersion() + "\u0000" + reason);
    String completed = repository.completedReviewFingerprint(actor, route, key);
    if (completed != null) {
      if (!completed.equals(fingerprint)) throw reviewConflict();
      return mapper.toResponse(repository.find(id));
    }
    if (!repository.claimCorrection(actor, route, key, fingerprint)
        || repository.decide(id, input.expectedVersion(), actor, decision) != 1) {
      throw reviewConflict();
    }
    repository.insertCorrectionEvent(id, actor, input.decision(), reason);
    repository.enqueueReview(id, protocol(id), decision);
    complete(actor, route, key, id);
    return mapper.toResponse(repository.find(id));
  }

  private ServiceFailure reviewConflict() {
    return new ServiceFailure(
        ServiceFailure.Kind.STATE_CONFLICT, "A notificação ou a chave de revisão já foi utilizada");
  }

  private String protocol(UUID id) {
    return "VET-" + id.toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
  }

  private void complete(long actor, String route, UUID key, UUID resource) {
    repository.completeCorrection(actor, route, key, resource);
  }

  private Authentication requireRole(String... roles) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken
        || !hasRole(authentication, roles))
      throw new org.springframework.security.access.AccessDeniedException(
          "Papel veterinário obrigatório");
    return authentication;
  }

  private boolean hasRole(Authentication authentication, String... roles) {
    Set<String> required = Set.of(roles);
    return authentication.getAuthorities().stream()
        .anyMatch(authority -> required.contains(authority.getAuthority()));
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

  private int validatedAgeBand(VetNotificationRequest input) {
    if (input.notificationDate() != null && input.notificationDate().isAfter(LocalDate.now())) {
      throw new ServiceFailure(ServiceFailure.Kind.CONTENT_INVALID, "Data de notificação futura");
    }

    BigDecimal age = input.ageValue();
    String reason = input.ageUnknownReason();
    if ("UNKNOWN".equals(input.ageUnit())) {
      if (age == null && reason != null && !reason.isBlank() && reason.length() <= 80) return 0;
      throw invalidAge();
    }
    if (age == null
        || reason != null && !reason.isBlank()
        || age.stripTrailingZeros().scale() > 0
        || age.signum() < 0) throw invalidAge();

    int years =
        switch (input.ageUnit()) {
          case "YEARS" -> age.compareTo(BigDecimal.valueOf(40)) <= 0 ? age.intValueExact() : -1;
          case "MONTHS" ->
              age.compareTo(BigDecimal.valueOf(480)) <= 0 ? age.intValueExact() / 12 : -1;
          default -> -1;
        };
    if (years < 0) throw invalidAge();
    if (years == 0) return 1;
    if (years <= 3) return 2;
    if (years <= 6) return 3;
    if (years <= 10) return 4;
    return 5;
  }

  private ServiceFailure invalidAge() {
    return new ServiceFailure(
        ServiceFailure.Kind.CONTENT_INVALID, "Idade ou motivo de ausência inválido");
  }

  private boolean matches(
      ExistingVetNotification existing, VetNotificationRequest input, int ageBand) {
    return Objects.equals(existing.clinicId(), input.clinicId())
        && existing.speciesCode() == input.speciesCode()
        && Objects.equals(existing.sexCode(), input.sexCode())
        && existing.castrationCode() == input.castrationCode()
        && existing.ageBandCode() == ageBand
        && Objects.equals(
            existing.ageUnknownReason(),
            input.ageUnknownReason() == null ? null : input.ageUnknownReason().trim())
        && Objects.equals(existing.breedName(), input.breedName())
        && Objects.equals(existing.mixedBreed(), input.mixedBreed())
        && Objects.equals(existing.notificationDate(), input.notificationDate())
        && Objects.equals(
            existing.notificationMunicipalityIbge(), input.notificationMunicipalityIbge())
        && Objects.equals(
            existing.territoryBasis(),
            input.residenceMunicipalityIbge() == null
                ? "UNKNOWN_TERRITORY"
                : "ANIMAL_RESIDENCE_VERIFIED")
        && Objects.equals(existing.municipalityIbge(), input.residenceMunicipalityIbge())
        && Objects.equals(existing.neighborhoodId(), input.residenceTerritoryCode());
  }
}
