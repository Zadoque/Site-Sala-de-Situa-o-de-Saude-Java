package com.example.nss.veterinary.controller;

import com.example.nss.veterinary.dto.ClinicCreateInput;
import com.example.nss.veterinary.dto.ClinicResponse;
import com.example.nss.veterinary.dto.ClinicStatusInput;
import com.example.nss.veterinary.dto.ClinicAgentAssignInput;
import com.example.nss.veterinary.dto.ClinicInvitationInput;
import com.example.nss.veterinary.dto.InvitationAcceptInput;
import com.example.nss.veterinary.entity.ClinicCommand;
import com.example.nss.veterinary.entity.ClinicPage;
import com.example.nss.veterinary.entity.ClinicView;
import com.example.nss.veterinary.service.ClinicService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/clinics")
@RequiredArgsConstructor
public class ClinicController {
  private final ClinicService service;

  @PostMapping
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public ResponseEntity<ClinicResponse> create(@Valid @RequestBody ClinicCreateInput input, Authentication auth) {
    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(service.create(new ClinicCommand(input.name(), input.municipalityIbge(), input.postalCode(), input.address(), input.cnpj(), input.source()), auth.getName())));
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','REPRESENTANTE_CLINICA')")
  public ClinicPageResponse page(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size, Authentication auth) {
    ClinicPage result = service.page(page, size, auth.getName());
    return new ClinicPageResponse(result.items().stream().map(this::toResponse).toList(), result.page(), result.size(), result.totalElements(), (int) Math.ceil((double) result.totalElements() / result.size()));
  }

  @GetMapping("/{clinicId}")
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','REPRESENTANTE_CLINICA')")
  public ClinicResponse find(@PathVariable UUID clinicId) { return toResponse(service.find(clinicId)); }

  @PostMapping("/{clinicId}/status")
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL')")
  public ClinicResponse status(@PathVariable UUID clinicId, @RequestHeader("If-Match") String etag, @Valid @RequestBody ClinicStatusInput input) {
    return toResponse(service.changeStatus(clinicId, input.status(), input.reason(), etag));
  }

  @PostMapping("/{clinicId}/agents")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL')")
  public void assignAgent(@PathVariable UUID clinicId, @Valid @RequestBody ClinicAgentAssignInput input, Authentication auth) {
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
  public void revokeMember(@PathVariable UUID clinicId, @PathVariable long userId, Authentication auth) {
    boolean broad = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_CHEFE_GERAL"));
    service.revokeMember(clinicId, userId, auth.getName(), broad);
  }

  @PostMapping("/{clinicId}/invitations")
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public ResponseEntity<InvitationQueuedResponse> invite(@PathVariable UUID clinicId, @Valid @RequestBody ClinicInvitationInput input, Authentication auth) {
    service.invite(clinicId, input.email(), input.reason(), auth.getName());
    return ResponseEntity.accepted().body(new InvitationQueuedResponse(true, "Convite registrado para envio; válido por 72 horas."));
  }

  public record InvitationQueuedResponse(boolean accepted, String message) {}

  @PostMapping("/invitations/accept")
  @PreAuthorize("isAuthenticated()")
  public ClinicResponse accept(@Valid @RequestBody InvitationAcceptInput input, Authentication auth) {
    return toResponse(service.acceptInvitation(input.token(), auth.getName()));
  }

  private ClinicResponse toResponse(ClinicView v) { return new ClinicResponse(v.id(), v.name(), v.municipalityIbge(), v.status(), v.address(), v.version()); }
  public record ClinicPageResponse(java.util.List<ClinicResponse> items, int page, int size, long totalElements, int totalPages) {}
}
