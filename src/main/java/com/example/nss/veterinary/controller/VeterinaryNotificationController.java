package com.example.nss.veterinary.controller;

import com.example.nss.veterinary.dto.request.VetCorrectionRequest;
import com.example.nss.veterinary.dto.request.VetNotificationRequest;
import com.example.nss.veterinary.dto.response.VetNotificationPageResponse;
import com.example.nss.veterinary.dto.response.VetNotificationResponse;
import com.example.nss.veterinary.service.VeterinaryNotificationService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/animal/notifications")
@RequiredArgsConstructor
public class VeterinaryNotificationController {
  private final VeterinaryNotificationService service;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('ADMIN','REPRESENTANTE_CLINICA')")
  public VetNotificationResponse submit(
      @Valid @RequestBody VetNotificationRequest input,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      Authentication auth) {
    return service.submit(input, auth.getName(), idempotencyKey);
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','REPRESENTANTE_CLINICA')")
  public VetNotificationPageResponse page(
      @RequestParam UUID clinicId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      Authentication auth) {
    boolean broad =
        auth.getAuthorities().stream()
            .anyMatch(
                a ->
                    a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_CHEFE_GERAL")
                        || a.getAuthority().equals("ROLE_AGENTE_EPIDEMIOLOGICO"));
    return service.page(clinicId, page, size, auth.getName(), broad);
  }

  @PostMapping("/{notificationId}/corrections")
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','REPRESENTANTE_CLINICA')")
  public VetNotificationResponse correct(
      @PathVariable UUID notificationId,
      @Valid @RequestBody VetCorrectionRequest input,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      Authentication auth) {
    return service.correct(notificationId, input, auth.getName(), idempotencyKey);
  }
}
