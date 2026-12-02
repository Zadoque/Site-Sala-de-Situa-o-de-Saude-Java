package com.example.nss.user.controller;

import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.request.AccountInvitationRequest;
import com.example.nss.user.dto.request.ActivationRequest;
import com.example.nss.user.dto.response.InvitationResponse;
import com.example.nss.user.dto.response.ManagedUserResponse;
import com.example.nss.user.dto.response.UserPageResponse;
import com.example.nss.user.entity.AccountInvitationCommand;
import com.example.nss.user.service.AdminUserService;
import com.example.nss.user.service.StepUpProofService;
import com.example.nss.user.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {
  private final AdminUserService service;
  private final UserMapper mapper;
  private final UserService users;
  private final StepUpProofService stepUpProofs;

  @GetMapping
  public UserPageResponse search(
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "60") int size) {
    if (page < 0 || size < 1 || size > 60) {
      throw new IllegalArgumentException("page deve ser >= 0 e size deve estar entre 1 e 60");
    }
    return mapper.toPageResponse(service.search(search, page, size));
  }

  @PostMapping
  public ResponseEntity<ManagedUserResponse> invite(
      @Valid @RequestBody AccountInvitationRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            mapper.toManagedResponse(
                service.invite(
                    new AccountInvitationCommand(request.email(), request.accountType()))));
  }

  @PatchMapping("/{id}/activation")
  public ManagedUserResponse activation(
      @PathVariable Long id, @Valid @RequestBody ActivationRequest request, Authentication auth) {
    return mapper.toManagedResponse(service.setActive(id, request.active(), auth.getName()));
  }

  @PostMapping("/{id}/password-reset")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reset(
      @PathVariable Long id,
      @RequestHeader("X-Step-Up-Proof") String stepUpProof,
      Authentication authentication) {
    stepUpProofs.requireValid(stepUpProof, users.entityByEmail(authentication.getName()));
    service.resetPassword(id);
  }

  @GetMapping("/invitations")
  public List<InvitationResponse> invitations() {
    return service.invitations().stream().map(mapper::toInvitationResponse).toList();
  }

  @PostMapping("/invitations/{id}/renew")
  public InvitationResponse renew(@PathVariable Long id) {
    return mapper.toInvitationResponse(service.renewInvitation(id));
  }

  @PostMapping("/invitations/{id}/cancel")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void cancel(@PathVariable Long id) {
    service.cancelInvitation(id);
  }
}
