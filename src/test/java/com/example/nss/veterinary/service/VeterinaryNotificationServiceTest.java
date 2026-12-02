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

import com.example.nss.veterinary.dto.mapper.VetNotificationMapper;
import com.example.nss.shared.exception.ServiceFailure;
import com.example.nss.veterinary.dto.request.VetCorrectionRequest;
import com.example.nss.veterinary.dto.request.VetNotificationRequest;
import com.example.nss.veterinary.repository.ExistingVetNotification;
import com.example.nss.veterinary.repository.VetNotificationRow;
import com.example.nss.veterinary.repository.VeterinaryNotificationRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class VeterinaryNotificationServiceTest {
  private final VeterinaryNotificationRepository repository =
      mock(VeterinaryNotificationRepository.class);
  private final VeterinaryNotificationService service =
      new VeterinaryNotificationService(repository, new VetNotificationMapper());

  @Test
  void submissionPersistsAgeBandAndVerifiedMunicipality() {
    UUID clinic = UUID.randomUUID();
    UUID event = UUID.randomUUID();
    var request = request(clinic, new BigDecimal("6"), "MONTHS", "3301009");
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.hasActiveClinic(clinic, 7L)).thenReturn(true);

    var response = service.submit(request, "vet@nss.test", event.toString());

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
    when(repository.userId("outsider@nss.test")).thenReturn(9L);
    when(repository.hasActiveClinic(clinic, 9L)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () ->
            service.submit(
                request(clinic, BigDecimal.ONE, "YEARS", null),
                "outsider@nss.test",
                UUID.randomUUID().toString()));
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

    var response = service.submit(request, "vet@nss.test", event.toString());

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
            service.submit(
                request(clinic, BigDecimal.TEN, "YEARS", "3301009"),
                "vet@nss.test",
                event.toString()));
  }

  @Test
  void replaysCompletedCancellationFromItsIdempotencyRecord() {
    UUID notification = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    UUID resource = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.completedCorrection(7L, "notification:correct:" + notification, key))
        .thenReturn(resource);
    when(repository.find(resource)).thenReturn(row(resource, "CANCELLED"));

    var result =
        service.correct(
            notification,
            new VetCorrectionRequest("CANCELLATION", "reason with detail", null),
            "vet@nss.test",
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
        "vet@nss.test",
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
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.claimCorrection(eq(7L), any(), eq(key), any())).thenReturn(false);

    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.correct(
                notification,
                new VetCorrectionRequest("CANCELLATION", "reason with detail", null),
                "vet@nss.test",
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
        "vet@nss.test",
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
                "vet@nss.test",
                key.toString()));
    verify(repository, never()).supersede(notification);
  }

  @Test
  void rejectsScopedPageWithoutActiveMembershipAndAcceptsBroadScope() {
    UUID clinic = UUID.randomUUID();
    when(repository.userId("vet@nss.test")).thenReturn(7L);
    when(repository.isActiveMember(clinic, 7L)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class, () -> service.page(clinic, 0, 20, "vet@nss.test", false));
    when(repository.count(clinic, 7L, true)).thenReturn(0L);
    when(repository.page(clinic, 7L, true, 20, 0)).thenReturn(java.util.List.of());
    assertEquals(0, service.page(clinic, 0, 20, "vet@nss.test", true).totalElements());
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
        "ANIMAL_RESIDENCE_VERIFIED",
        request.residenceMunicipalityIbge(),
        request.residenceTerritoryCode());
  }

  private VetNotificationRow row(UUID id, String status) {
    return new VetNotificationRow(
        id, UUID.randomUUID(), status, Instant.parse("2026-11-20T00:00:00Z"), 0);
  }

  private VetNotificationRequest request(
      UUID clinic, BigDecimal age, String ageUnit, String municipality) {
    return new VetNotificationRequest(
        clinic,
        LocalDate.of(2026, 11, 20),
        1,
        "F",
        1,
        age,
        ageUnit,
        null,
        "SRD",
        true,
        municipality,
        municipality == null ? null : "MUN-" + municipality,
        municipality == null ? null : "VERIFIED",
        true);
  }
}
