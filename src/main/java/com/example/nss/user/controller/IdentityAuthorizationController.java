package com.example.nss.user.controller;

import com.example.nss.user.dto.request.GrantChangeInput;
import com.example.nss.user.dto.request.RoleChangeInput;
import com.example.nss.user.dto.response.UserSummaryResponse;
import com.example.nss.user.entity.UserAuthorizationSummary;
import com.example.nss.user.service.IdentityAuthorizationService;
import com.example.nss.user.service.UserService;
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
  private final UserService users;
  private final com.example.nss.user.security.JwtService jwt;

  @PostMapping("/roles") @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL')")
  public UserSummaryResponse role(@PathVariable long userId, @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody RoleChangeInput input, Authentication authentication) {
    verifyStepUp(input.stepUpProof(), authentication);
    return response(service.assignRole(userId, users.entityByEmail(authentication.getName()).getId(), input.role(), input.reason(), key));
  }

  @DeleteMapping("/roles/{role}") @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL')")
  public UserSummaryResponse revokeRole(@PathVariable long userId, @PathVariable String role, @RequestHeader("Idempotency-Key") String key, @RequestHeader("X-Step-Up-Proof") String proof, @RequestParam(defaultValue="revogação administrativa") String reason, Authentication authentication) {
    var actor = users.entityByEmail(authentication.getName());
    if (!jwt.isStepUpProofValid(proof, actor)) throw new org.springframework.security.access.AccessDeniedException("Step-up inválido ou expirado");
    return response(service.revokeRole(userId, actor.getId(), role, reason, key));
  }

  @PostMapping("/grants") @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public UserSummaryResponse grant(@PathVariable long userId, @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody GrantChangeInput input, Authentication authentication) {
    return response(service.assignGrant(userId, users.entityByEmail(authentication.getName()).getId(), input.permission(), input.reason(), input.clinicId(), key));
  }

  @DeleteMapping("/grants/{permission}") @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public UserSummaryResponse revokeGrant(@PathVariable long userId, @PathVariable String permission, @RequestHeader("Idempotency-Key") String key, @RequestParam(defaultValue="revogação administrativa") String reason, @RequestParam(required=false) java.util.UUID clinicId, Authentication authentication) {
    var actor = users.entityByEmail(authentication.getName());
    return response(service.revokeGrant(userId, actor.getId(), permission, reason, clinicId, key));
  }

  private void verifyStepUp(String proof, Authentication authentication) {
    var actor = users.entityByEmail(authentication.getName());
    if (!jwt.isStepUpProofValid(proof, actor)) throw new org.springframework.security.access.AccessDeniedException("Step-up inválido ou expirado");
  }

  private UserSummaryResponse response(UserAuthorizationSummary value) {
    return new UserSummaryResponse(value.id(), value.displayName(), value.email(), value.roles(),
        value.permissions(), value.accountVersion(), value.active(), value.grants());
  }
}
