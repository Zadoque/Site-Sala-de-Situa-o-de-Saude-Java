package com.example.nss.veterinary.service;

import com.example.nss.shared.exception.ServiceFailure;
import com.example.nss.veterinary.dto.mapper.VetNotificationMapper;
import com.example.nss.veterinary.dto.request.VetCorrectionRequest;
import com.example.nss.veterinary.dto.request.VetNotificationRequest;
import com.example.nss.veterinary.dto.response.VetNotificationPageResponse;
import com.example.nss.veterinary.dto.response.VetNotificationResponse;
import com.example.nss.veterinary.repository.ExistingVetNotification;
import com.example.nss.veterinary.repository.VetNotificationRow;
import com.example.nss.veterinary.repository.VeterinaryNotificationRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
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
    Authentication authentication = requireRole("ROLE_ADMIN", "ROLE_REPRESENTANTE_CLINICA");
    String principal = authentication.getName();
    UUID sourceEvent = UUID.fromString(idempotencyKey);
    Long actor = repository.userId(principal);
    if (!repository.hasActiveClinic(input.clinicId(), actor))
      throw new org.springframework.security.access.AccessDeniedException(
          "Vínculo clínico ativo necessário");
    ExistingVetNotification value = repository.findBySourceEvent(sourceEvent);
    if (value != null) {
      if (!matches(value, input))
        throw new ServiceFailure(
            ServiceFailure.Kind.STATE_CONFLICT,
            "Idempotency-Key reutilizado com conteúdo diferente");
      return mapper.toResponse(value.row());
    }
    UUID id = UUID.randomUUID();
    String territory =
        input.residenceMunicipalityIbge() == null
            ? "UNKNOWN_TERRITORY"
            : "ANIMAL_RESIDENCE_VERIFIED";
    int ageBand = ageBand(input.ageValue(), input.ageUnit());
    repository.insertSubmission(id, input, actor, ageBand, territory, sourceEvent);
    repository.insertSubmitEvent(id, actor);
    repository.enqueueReceipt(
        id,
        principal,
        input.clinicId(),
        "VET-" + id.toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT));
    return mapper.toResponse(
        new VetNotificationRow(id, input.clinicId(), "SUBMITTED", java.time.Instant.now(), 0));
  }

  @Transactional(readOnly = true)
  public VetNotificationPageResponse page(UUID clinicId, int page, int size) {
    Authentication authentication =
        requireRole(
            "ROLE_ADMIN",
            "ROLE_CHEFE_GERAL",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_REPRESENTANTE_CLINICA");
    String principal = authentication.getName();
    boolean broadScope =
        hasRole(authentication, "ROLE_ADMIN", "ROLE_CHEFE_GERAL", "ROLE_AGENTE_EPIDEMIOLOGICO");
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
    return new VetNotificationPageResponse(items, page, size, total);
  }

  @Transactional
  public VetNotificationResponse correct(
      UUID notificationId, VetCorrectionRequest input, String idempotencyKey) {
    Authentication authentication =
        requireRole("ROLE_ADMIN", "ROLE_CHEFE_GERAL", "ROLE_REPRESENTANTE_CLINICA");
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
    UUID id = UUID.randomUUID();
    String territory =
        corrected.residenceMunicipalityIbge() == null
            ? "UNKNOWN_TERRITORY"
            : "ANIMAL_RESIDENCE_VERIFIED";
    repository.insertRectification(
        id,
        original,
        actor,
        notificationId,
        corrected,
        ageBand(corrected.ageValue(), corrected.ageUnit()),
        territory);
    repository.supersede(notificationId);
    repository.insertCorrectionEvent(id, actor, "RECTIFY", input.reason());
    complete(actor, route, key, id);
    return mapper.toResponse(repository.find(id));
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

  private int ageBand(java.math.BigDecimal value, String unit) {
    if (value == null || "UNKNOWN".equals(unit)) return 0;
    java.math.BigDecimal years =
        "MONTHS".equals(unit)
            ? value.divide(java.math.BigDecimal.valueOf(12), java.math.MathContext.DECIMAL64)
            : value;
    if (years.compareTo(java.math.BigDecimal.ONE) < 0) return 1;
    if (years.compareTo(java.math.BigDecimal.valueOf(3)) < 0) return 2;
    if (years.compareTo(java.math.BigDecimal.valueOf(7)) < 0) return 3;
    if (years.compareTo(java.math.BigDecimal.valueOf(10)) < 0) return 4;
    return 5;
  }

  private boolean matches(ExistingVetNotification existing, VetNotificationRequest input) {
    return Objects.equals(existing.clinicId(), input.clinicId())
        && existing.speciesCode() == input.speciesCode()
        && Objects.equals(existing.sexCode(), input.sexCode())
        && existing.castrationCode() == input.castrationCode()
        && existing.ageBandCode() == ageBand(input.ageValue(), input.ageUnit())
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
