package com.example.nss.veterinary.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.shared.exception.ServiceFailure;
import com.example.nss.veterinary.dto.mapper.VetNotificationMapper;
import com.example.nss.veterinary.dto.request.VetCorrectionRequest;
import com.example.nss.veterinary.dto.request.VetNotificationRequest;
import com.example.nss.veterinary.dto.request.VeterinaryReviewRequest;
import com.example.nss.veterinary.repository.ExistingVetNotification;
import com.example.nss.veterinary.repository.VetNotificationRow;
import com.example.nss.veterinary.repository.VeterinaryNotificationRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class VeterinaryNotificationServiceTest {
  private static final VetNotificationMapper MAPPER =
      Mappers.getMapper(VetNotificationMapper.class);

  private final VeterinaryNotificationRepository repository =
      mock(VeterinaryNotificationRepository.class);
  private final VeterinaryNotificationService service =
      new VeterinaryNotificationService(repository, MAPPER);

  @BeforeEach
  void authenticateClinicRepresentative() {
    authenticate("vet@nss.test", "ROLE_REPRESENTANTE_CLINICA");
    when(repository.completedReviewFingerprint(anyLong(), eq("notification:submit"), any()))
        .thenReturn(null);
    when(repository.claimCorrection(anyLong(), eq("notification:submit"), any(), any()))
        .thenReturn(true);
  }

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void submissionPersistsAgeBandAndVerifiedMunicipality() {
    UUID clinic = UUID.randomUUID();
    UUID event = UUID.randomUUID();
    var request = request(clinic, new BigDecimal("6"), "MONTHS", "3301009");
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.hasActiveClinic(clinic, 7L)).thenReturn(true);

    var response = service.submit(request, event.toString());

    assertEquals("SUBMITTED", response.status());
    verify(repository)
        .insertSubmission(
            any(UUID.class),
            eq(request),
            eq(7L),
            eq(1),
            eq("ANIMAL_RESIDENCE_VERIFIED"),
            eq(event));
  }

  @Test
  void requiresActiveClinicMembershipBeforeReadingAnExistingEvent() {
    UUID clinic = UUID.randomUUID();
    authenticate("outsider@nss.test", "ROLE_REPRESENTANTE_CLINICA");
    when(repository.userId("outsider@nss.test")).thenReturn(9L);
    when(repository.hasActiveClinic(clinic, 9L)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () ->
            service.submit(
                request(clinic, BigDecimal.ONE, "YEARS", null), UUID.randomUUID().toString()));
    verify(repository).hasActiveClinic(clinic, 9L);
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).findBySourceEvent(any());
  }

  @Test
  void replaysMatchingSubmissionWithoutWritingAnotherNotification() {
    UUID clinic = UUID.randomUUID();
    UUID event = UUID.randomUUID();
    var request = request(clinic, new BigDecimal("2"), "YEARS", "3301009");
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.hasActiveClinic(clinic, 7L)).thenReturn(true);
    when(repository.findBySourceEvent(event)).thenReturn(existing(request));

    var response = service.submit(request, event.toString());

    assertEquals("SUBMITTED", response.status());
    verify(repository, never()).insertSubmission(any(), any(), anyLong(), anyInt(), any(), any());
  }

  @Test
  void rejectsReusedSubmissionKeyWithDifferentPayload() {
    UUID clinic = UUID.randomUUID();
    UUID event = UUID.randomUUID();
    var request = request(clinic, BigDecimal.ONE, "YEARS", "3301009");
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.hasActiveClinic(clinic, 7L)).thenReturn(true);
    when(repository.findBySourceEvent(event)).thenReturn(existing(request));

    assertThrows(
        ServiceFailure.class,
        () ->
            service.submit(request(clinic, BigDecimal.TEN, "YEARS", "3301009"), event.toString()));
  }

  @Test
  void replaysCompletedCancellationFromItsIdempotencyRecord() {
    UUID notification = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    UUID resource = UUID.randomUUID();
    UUID clinic = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.lockNotificationClinic(notification)).thenReturn(clinic);
    when(repository.isActiveMember(clinic, 7L)).thenReturn(true);
    when(repository.completedCorrection(7L, "notification:correct:" + notification, key))
        .thenReturn(resource);
    when(repository.find(resource)).thenReturn(row(resource, "CANCELLED"));

    var result =
        service.correct(
            notification,
            new VetCorrectionRequest("CANCELLATION", "reason with detail", null),
            key.toString());

    assertEquals(resource, result.id());
    verify(repository, never()).claimCorrection(anyLong(), any(), any(), any());
  }

  @Test
  void cancellationClaimsThenRecordsEventAndCompletesIdempotency() {
    UUID notification = UUID.randomUUID();
    UUID clinic = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.claimCorrection(
            eq(7L), eq("notification:correct:" + notification), eq(key), any()))
        .thenReturn(true);
    when(repository.lockNotificationClinic(notification)).thenReturn(clinic);
    when(repository.isActiveMember(clinic, 7L)).thenReturn(true);
    when(repository.find(notification)).thenReturn(row(notification, "CANCELLED"));

    service.correct(
        notification,
        new VetCorrectionRequest("CANCELLATION", "reason with detail", null),
        key.toString());

    verify(repository).cancel(notification);
    verify(repository).insertCorrectionEvent(notification, 7L, "CANCEL", "reason with detail");
    verify(repository)
        .completeCorrection(7L, "notification:correct:" + notification, key, notification);
  }

  @Test
  void rejectsCorrectionWhenIdempotencyClaimIsAlreadyTaken() {
    UUID notification = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    UUID clinic = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.lockNotificationClinic(notification)).thenReturn(clinic);
    when(repository.isActiveMember(clinic, 7L)).thenReturn(true);
    when(repository.claimCorrection(eq(7L), any(), eq(key), any())).thenReturn(false);

    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.correct(
                notification,
                new VetCorrectionRequest("CANCELLATION", "reason with detail", null),
                key.toString()));
  }

  @Test
  void rectificationCreatesReplacementAndSupersedesOriginal() {
    UUID notification = UUID.randomUUID();
    UUID clinic = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    var corrected = request(clinic, new BigDecimal("8"), "YEARS", null);
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.claimCorrection(eq(7L), any(), eq(key), any())).thenReturn(true);
    when(repository.lockNotificationClinic(notification)).thenReturn(clinic);
    when(repository.isActiveMember(clinic, 7L)).thenReturn(true);
    when(repository.find(any())).thenReturn(row(notification, "SUBMITTED"));

    service.correct(
        notification,
        new VetCorrectionRequest("RECTIFICATION", "reason with detail", corrected),
        key.toString());

    verify(repository)
        .insertRectification(
            any(UUID.class),
            eq(clinic),
            eq(7L),
            eq(notification),
            eq(corrected),
            eq(4),
            eq("UNKNOWN_TERRITORY"));
    verify(repository).supersede(notification);
  }

  @Test
  void rejectsRectificationWithoutCorrectedDataAndDoesNotChangeOriginal() {
    UUID notification = UUID.randomUUID();
    UUID clinic = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.claimCorrection(eq(7L), any(), eq(key), any())).thenReturn(true);
    when(repository.lockNotificationClinic(notification)).thenReturn(clinic);
    when(repository.isActiveMember(clinic, 7L)).thenReturn(true);

    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.correct(
                notification,
                new VetCorrectionRequest("RECTIFICATION", "reason with detail", null),
                key.toString()));
    verify(repository, never()).supersede(notification);
  }

  @Test
  void rejectsScopedPageWithoutActiveMembershipAndAcceptsBroadScope() {
    UUID clinic = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.isActiveMember(clinic, 7L)).thenReturn(false);

    assertThrows(AccessDeniedException.class, () -> service.page(clinic, 0, 20));
    authenticate("agent@nss.test", "ROLE_AGENTE_EPIDEMIOLOGICO");
    when(repository.userId("agent@nss.test")).thenReturn(7L);
    when(repository.count(clinic, 7L, true)).thenReturn(0L);
    when(repository.page(clinic, 7L, true, 20, 0)).thenReturn(java.util.List.of());
    assertEquals(0, service.page(clinic, 0, 20).totalElements());
  }

  @Test
  void requiresUseCaseRoleBeforeLookingUpTheSuppliedRequest() {
    authenticate("vet@nss.test", "ROLE_USUARIO_COMUM");

    assertThrows(
        AccessDeniedException.class,
        () ->
            service.submit(
                request(UUID.randomUUID(), BigDecimal.ONE, "YEARS", null),
                UUID.randomUUID().toString()));
    org.mockito.Mockito.verifyNoInteractions(repository);
  }

  @Test
  void revokedClinicMemberCannotReplayACompletedCorrection() {
    UUID notification = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    UUID clinic = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.lockNotificationClinic(notification)).thenReturn(clinic);
    when(repository.isActiveMember(clinic, 7L)).thenReturn(false);
    when(repository.completedCorrection(7L, "notification:correct:" + notification, key))
        .thenReturn(UUID.randomUUID());

    assertThrows(
        AccessDeniedException.class,
        () ->
            service.correct(
                notification,
                new VetCorrectionRequest("CANCELLATION", "reason with detail", null),
                key.toString()));
    verify(repository, never()).completedCorrection(anyLong(), any(), any());
    verify(repository, never()).claimCorrection(anyLong(), any(), any(), any());
  }

  @Test
  void classifiesThreeCompletedYearsInTheSameBandAsFortySevenMonths() {
    UUID clinic = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.hasActiveClinic(clinic, 7L)).thenReturn(true);

    var months = request(clinic, new BigDecimal("47"), "MONTHS", null);
    service.submit(months, UUID.randomUUID().toString());

    verify(repository).insertSubmission(any(), eq(months), eq(7L), eq(2), any(), any());
  }

  @Test
  void rejectsNegativeFractionalAndInconsistentAgeBeforeWriting() {
    UUID clinic = UUID.randomUUID();
    var key = UUID.randomUUID().toString();
    for (var input :
        java.util.List.of(
            request(clinic, new BigDecimal("-1"), "YEARS", null),
            request(clinic, new BigDecimal("0.5"), "MONTHS", null),
            request(clinic, new BigDecimal("35"), "UNKNOWN", null),
            request(clinic, null, "UNKNOWN", null),
            request(clinic, new BigDecimal("481"), "MONTHS", null))) {
      var error = assertThrows(ServiceFailure.class, () -> service.submit(input, key));
      assertEquals(ServiceFailure.Kind.CONTENT_INVALID, error.kind());
    }
    verify(repository, never()).insertSubmission(any(), any(), anyLong(), anyInt(), any(), any());
  }

  @Test
  void scopedAgentValidatesWithAnEventAndInformsTheSubmitter() {
    authenticate("agent@nss.test", "ROLE_AGENTE_EPIDEMIOLOGICO");
    UUID id = UUID.randomUUID();
    UUID clinic = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    String route = "notification:review:" + id;
    when(repository.userId("agent@nss.test")).thenReturn(7L);
    when(repository.lockNotificationClinic(id)).thenReturn(clinic);
    when(repository.hasActiveClinic(clinic, 7L)).thenReturn(true);
    when(repository.claimCorrection(eq(7L), eq(route), eq(key), any())).thenReturn(true);
    when(repository.decide(id, 0L, 7L, "VALIDATED")).thenReturn(1);
    when(repository.find(id)).thenReturn(row(id, "VALIDATED"));

    var result =
        service.review(
            id, new VeterinaryReviewRequest("VALIDATE", " Conferido ", 0L), key.toString());

    assertEquals("VALIDATED", result.status());
    verify(repository).insertCorrectionEvent(id, 7L, "VALIDATE", "Conferido");
    verify(repository).enqueueReview(eq(id), any(), eq("VALIDATED"));
    verify(repository).completeCorrection(7L, route, key, id);
  }

  @Test
  void reviewConflictAndInactiveScopeDoNotWriteEvents() {
    authenticate("agent@nss.test", "ROLE_AGENTE_EPIDEMIOLOGICO");
    UUID id = UUID.randomUUID();
    UUID clinic = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    when(repository.userId("agent@nss.test")).thenReturn(7L);
    when(repository.lockNotificationClinic(id)).thenReturn(clinic);
    when(repository.hasActiveClinic(clinic, 7L)).thenReturn(false, true);
    when(repository.claimCorrection(eq(7L), any(), eq(key), any())).thenReturn(true);
    var input = new VeterinaryReviewRequest("VALIDATE", "Conferido", 1L);

    assertThrows(AccessDeniedException.class, () -> service.review(id, input, key.toString()));
    var conflict =
        assertThrows(ServiceFailure.class, () -> service.review(id, input, key.toString()));

    assertEquals(ServiceFailure.Kind.STATE_CONFLICT, conflict.kind());
    verify(repository, never()).insertCorrectionEvent(any(), anyLong(), any(), any());
    verify(repository, never()).enqueueReview(any(), any(), any());
  }

  private void authenticate(String email, String... roles) {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken(email, "n/a", roles));
  }

  private ExistingVetNotification existing(VetNotificationRequest request) {
    return new ExistingVetNotification(
        row(UUID.randomUUID(), "SUBMITTED"),
        request.clinicId(),
        request.speciesCode(),
        request.sexCode(),
        request.castrationCode(),
        2,
        request.breedName(),
        request.mixedBreed(),
        request.notificationDate(),
        request.ageUnknownReason(),
        "ANIMAL_RESIDENCE_VERIFIED",
        request.notificationMunicipalityIbge(),
        request.residenceMunicipalityIbge(),
        request.residenceTerritoryCode(),
        7L);
  }

  private VetNotificationRow row(UUID id, String status) {
    return new VetNotificationRow(
        id, UUID.randomUUID(), status, Instant.parse("2026-11-20T00:00:00Z"), 0);
  }

  private VetNotificationRequest request(
      UUID clinic, BigDecimal age, String ageUnit, String municipality) {
    return new VetNotificationRequest(
        clinic,
        LocalDate.now().minusDays(1),
        1,
        "F",
        1,
        age,
        ageUnit,
        null,
        "SRD",
        true,
        municipality,
        municipality,
        municipality == null ? null : "MUN-" + municipality,
        municipality == null ? null : "VERIFIED",
        true);
  }
}
