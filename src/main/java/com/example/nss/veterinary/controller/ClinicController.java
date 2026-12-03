package com.example.nss.veterinary.controller;

import com.example.nss.veterinary.dto.request.ClinicAgentAssignRequest;
import com.example.nss.veterinary.dto.request.ClinicCreateRequest;
import com.example.nss.veterinary.dto.request.ClinicInvitationRequest;
import com.example.nss.veterinary.dto.request.ClinicStatusRequest;
import com.example.nss.veterinary.dto.request.InvitationAcceptRequest;
import com.example.nss.veterinary.dto.response.ClinicPageResponse;
import com.example.nss.veterinary.dto.response.ClinicResponse;
import com.example.nss.veterinary.dto.response.InvitationQueuedResponse;
import com.example.nss.veterinary.service.ClinicService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/clinics")
@RequiredArgsConstructor
public class ClinicController {
  private final ClinicService service;

  @PostMapping
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public ResponseEntity<ClinicResponse> create(@Valid @RequestBody ClinicCreateRequest input) {
    return ResponseEntity.status(HttpStatus.CREATED).body(service.create(input));
  }

  @GetMapping
  @PreAuthorize(
      "hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','REPRESENTANTE_CLINICA')")
  public ClinicPageResponse page(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return service.page(page, size);
  }

  @GetMapping("/{clinicId}")
  @PreAuthorize(
      "hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','REPRESENTANTE_CLINICA')")
  public ClinicResponse find(@PathVariable UUID clinicId) {
    return service.find(clinicId);
  }

  @PostMapping("/{clinicId}/status")
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL')")
  public ClinicResponse status(
      @PathVariable UUID clinicId,
      @RequestHeader("If-Match") String etag,
      @Valid @RequestBody ClinicStatusRequest input) {
    return service.changeStatus(clinicId, input.status(), input.reason(), etag);
  }

  @PostMapping("/{clinicId}/agents")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL')")
  public void assignAgent(
      @PathVariable UUID clinicId, @Valid @RequestBody ClinicAgentAssignRequest input) {
    service.assignAgent(clinicId, input.userId(), input.reason());
  }

  @DeleteMapping("/{clinicId}/agents/{userId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL')")
  public void revokeAgent(@PathVariable UUID clinicId, @PathVariable long userId) {
    service.revokeAgent(clinicId, userId);
  }

  @DeleteMapping("/{clinicId}/members/{userId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public void revokeMember(@PathVariable UUID clinicId, @PathVariable long userId) {
    service.revokeMember(clinicId, userId);
  }

  @PostMapping("/{clinicId}/invitations")
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public ResponseEntity<InvitationQueuedResponse> invite(
      @PathVariable UUID clinicId,
      @Valid @RequestBody ClinicInvitationRequest input,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    service.invite(clinicId, input.email(), input.reason(), idempotencyKey);
    return ResponseEntity.accepted()
        .body(
            new InvitationQueuedResponse(
                true, "Convite registrado para envio; válido por 72 horas."));
  }

  @PostMapping("/invitations/accept")
  @PreAuthorize("isAuthenticated()")
  public ClinicResponse accept(
      @Valid @RequestBody InvitationAcceptRequest input,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return service.acceptInvitation(input.token(), idempotencyKey);
  }
}
