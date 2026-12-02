package com.example.nss.user.controller;

import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.request.GrantChangeRequest;
import com.example.nss.user.dto.request.RoleChangeRequest;
import com.example.nss.user.dto.response.UserSummaryResponse;
import com.example.nss.user.service.IdentityAuthorizationService;
import com.example.nss.user.service.StepUpProofService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users/{userId}")
@RequiredArgsConstructor
public class IdentityAuthorizationController {
  private final IdentityAuthorizationService service;
  private final StepUpProofService stepUpProofs;
  private final UserMapper mapper;

  @PostMapping("/roles")
  @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL')")
  public UserSummaryResponse role(
      @PathVariable long userId,
      @RequestHeader("Idempotency-Key") String key,
      @Valid @RequestBody RoleChangeRequest input,
      Authentication authentication) {
    verifyStepUp(input.stepUpProof(), authentication);
    return mapper.toUserSummaryResponse(
        service.assignRole(
            userId,
            authentication.getName(),
            input.role(),
            input.reason(),
            key));
  }

  @DeleteMapping("/roles/{role}")
  @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL')")
  public UserSummaryResponse revokeRole(
      @PathVariable long userId,
      @PathVariable String role,
      @RequestHeader("Idempotency-Key") String key,
      @RequestHeader("X-Step-Up-Proof") String proof,
      @RequestParam(defaultValue = "revogação administrativa") String reason,
      Authentication authentication) {
    stepUpProofs.requireValid(proof, authentication.getName());
    return mapper.toUserSummaryResponse(
        service.revokeRole(userId, authentication.getName(), role, reason, key));
  }

  @PostMapping("/grants")
  @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public UserSummaryResponse grant(
      @PathVariable long userId,
      @RequestHeader("Idempotency-Key") String key,
      @Valid @RequestBody GrantChangeRequest input,
      Authentication authentication) {
    return mapper.toUserSummaryResponse(
        service.assignGrant(
            userId,
            authentication.getName(),
            input.permission(),
            input.reason(),
            input.clinicId(),
            key));
  }

  @DeleteMapping("/grants/{permission}")
  @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public UserSummaryResponse revokeGrant(
      @PathVariable long userId,
      @PathVariable String permission,
      @RequestHeader("Idempotency-Key") String key,
      @RequestParam(defaultValue = "revogação administrativa") String reason,
      @RequestParam(required = false) java.util.UUID clinicId,
      Authentication authentication) {
    return mapper.toUserSummaryResponse(
        service.revokeGrant(userId, authentication.getName(), permission, reason, clinicId, key));
  }

  private void verifyStepUp(String proof, Authentication authentication) {
    stepUpProofs.requireValid(proof, authentication.getName());
  }
}
