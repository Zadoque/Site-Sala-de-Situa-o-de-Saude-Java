package com.example.nss.veterinary.controller;

import com.example.nss.veterinary.dto.mapper.ClinicMapper;
import com.example.nss.veterinary.dto.request.ClinicAgentAssignRequest;
import com.example.nss.veterinary.dto.request.ClinicCreateRequest;
import com.example.nss.veterinary.dto.request.ClinicInvitationRequest;
import com.example.nss.veterinary.dto.request.ClinicStatusRequest;
import com.example.nss.veterinary.dto.request.InvitationAcceptRequest;
import com.example.nss.veterinary.dto.response.ClinicPageResponse;
import com.example.nss.veterinary.dto.response.ClinicResponse;
import com.example.nss.veterinary.dto.response.InvitationQueuedResponse;
import com.example.nss.veterinary.entity.ClinicCommand;
import com.example.nss.veterinary.entity.ClinicPage;
import com.example.nss.veterinary.service.ClinicService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/clinics")
@RequiredArgsConstructor
public class ClinicController {
  private final ClinicService service;
  private final ClinicMapper mapper;

  @PostMapping
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public ResponseEntity<ClinicResponse> create(
      @Valid @RequestBody ClinicCreateRequest input, Authentication auth) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            mapper.toResponse(
                service.create(
                    new ClinicCommand(
                        input.name(),
                        input.municipalityIbge(),
                        input.postalCode(),
                        input.address(),
                        input.cnpj(),
                        input.source()),
                    auth.getName())));
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','REPRESENTANTE_CLINICA')")
  public ClinicPageResponse page(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      Authentication auth) {
    ClinicPage result = service.page(page, size, auth.getName());
    return mapper.toPageResponse(result);
  }

  @GetMapping("/{clinicId}")
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','REPRESENTANTE_CLINICA')")
  public ClinicResponse find(@PathVariable UUID clinicId) {
    return mapper.toResponse(service.find(clinicId));
  }

  @PostMapping("/{clinicId}/status")
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL')")
  public ClinicResponse status(
      @PathVariable UUID clinicId,
      @RequestHeader("If-Match") String etag,
      @Valid @RequestBody ClinicStatusRequest input) {
    return mapper.toResponse(service.changeStatus(clinicId, input.status(), input.reason(), etag));
  }

  @PostMapping("/{clinicId}/agents")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL')")
  public void assignAgent(
      @PathVariable UUID clinicId,
      @Valid @RequestBody ClinicAgentAssignRequest input,
      Authentication auth) {
    service.assignAgent(clinicId, input.userId(), input.reason(), auth.getName());
  }

  @DeleteMapping("/{clinicId}/agents/{userId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL')")
  public void revokeAgent(@PathVariable UUID clinicId, @PathVariable long userId) {
    service.revokeAgent(clinicId, userId);
  }

  @DeleteMapping("/{clinicId}/members/{userId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public void revokeMember(
      @PathVariable UUID clinicId, @PathVariable long userId, Authentication auth) {
    boolean broad =
        auth.getAuthorities().stream()
            .anyMatch(
                a ->
                    a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_CHEFE_GERAL"));
    service.revokeMember(clinicId, userId, auth.getName(), broad);
  }

  @PostMapping("/{clinicId}/invitations")
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public ResponseEntity<InvitationQueuedResponse> invite(
      @PathVariable UUID clinicId,
      @Valid @RequestBody ClinicInvitationRequest input,
      Authentication auth) {
    service.invite(clinicId, input.email(), input.reason(), auth.getName());
    return ResponseEntity.accepted()
        .body(
            new InvitationQueuedResponse(
                true, "Convite registrado para envio; válido por 72 horas."));
  }

  @PostMapping("/invitations/accept")
  @PreAuthorize("isAuthenticated()")
  public ClinicResponse accept(
      @Valid @RequestBody InvitationAcceptRequest input, Authentication auth) {
    return mapper.toResponse(service.acceptInvitation(input.token(), auth.getName()));
  }
}
