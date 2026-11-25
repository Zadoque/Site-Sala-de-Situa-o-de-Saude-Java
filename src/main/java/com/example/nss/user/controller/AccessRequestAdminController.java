package com.example.nss.user.controller;

import com.example.nss.user.dto.request.AccessDecisionRequest;
import com.example.nss.user.dto.response.AccessRequestPageResponse;
import com.example.nss.user.dto.response.AccessRequestStatusResponse;
import com.example.nss.user.entity.AccessDecisionCommand;
import com.example.nss.user.entity.AccessRequestPage;
import com.example.nss.user.exception.StepUpRequiredException;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.service.AccessRequestService;
import com.example.nss.user.service.UserService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/access-requests")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL')")
public class AccessRequestAdminController {
  private final AccessRequestService service;
  private final UserService userService;
  private final JwtService jwtService;

  @GetMapping
  public AccessRequestPageResponse list(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    AccessRequestPage result = service.pending(page, size);
    var items =
        result.items().stream()
            .map(
                item ->
                    new com.example.nss.user.dto.response.AccessRequestStatusResponse(
                        item.id(), item.status(), item.createdAt(), item.emailVerifiedAt()))
            .toList();
    int pages = (int) Math.ceil((double) result.totalElements() / result.size());
    return new com.example.nss.user.dto.response.AccessRequestPageResponse(
        items,
        result.page(),
        result.size(),
        result.totalElements(),
        pages,
        result.page() + 1 < pages);
  }

  @PostMapping("/{requestId}/decision")
  public ResponseEntity<AccessRequestStatusResponse> decide(
      @PathVariable UUID requestId,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @RequestHeader("X-Step-Up-Proof") String stepUpProof,
      @Valid @RequestBody AccessDecisionRequest input,
      org.springframework.security.core.Authentication authentication) {
    var actor = userService.entityByEmail(authentication.getName());
    if (!jwtService.isStepUpProofValid(stepUpProof, actor)) {
      throw new StepUpRequiredException();
    }
    var result =
        service.decide(
            requestId,
            new AccessDecisionCommand(input.decision(), input.reason(), input.targetRoles()),
            idempotencyKey,
            authentication.getName());
    return ResponseEntity.ok(
        new com.example.nss.user.dto.response.AccessRequestStatusResponse(
            result.id(), result.status(), result.createdAt(), result.emailVerifiedAt()));
  }
}
