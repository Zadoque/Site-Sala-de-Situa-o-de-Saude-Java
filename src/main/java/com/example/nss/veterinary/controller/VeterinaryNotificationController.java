package com.example.nss.veterinary.controller;

import com.example.nss.veterinary.dto.request.VetCorrectionRequest;
import com.example.nss.veterinary.dto.request.VetNotificationRequest;
import com.example.nss.veterinary.dto.request.VeterinaryReviewRequest;
import com.example.nss.veterinary.dto.response.VetNotificationPageResponse;
import com.example.nss.veterinary.dto.response.VetNotificationResponse;
import com.example.nss.veterinary.service.VeterinaryNotificationService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/animal/notifications")
@RequiredArgsConstructor
public class VeterinaryNotificationController {
  private final VeterinaryNotificationService service;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','REPRESENTANTE_CLINICA')")
  public VetNotificationResponse submit(
      @Valid @RequestBody VetNotificationRequest input,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return service.submit(input, idempotencyKey);
  }

  @GetMapping
  @PreAuthorize(
      "hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','REPRESENTANTE_CLINICA')")
  public VetNotificationPageResponse page(
      @RequestParam UUID clinicId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.page(clinicId, page, size);
  }

  @PostMapping("/{notificationId}/review")
  @PreAuthorize("hasAnyRole('CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public VetNotificationResponse review(
      @PathVariable UUID notificationId,
      @Valid @RequestBody VeterinaryReviewRequest input,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return service.review(notificationId, input, idempotencyKey);
  }

  @PostMapping("/{notificationId}/corrections")
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','REPRESENTANTE_CLINICA')")
  public VetNotificationResponse correct(
      @PathVariable UUID notificationId,
      @Valid @RequestBody VetCorrectionRequest input,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return service.correct(notificationId, input, idempotencyKey);
  }
}
