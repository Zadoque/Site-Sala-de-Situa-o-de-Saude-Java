package com.example.nss.user.controller;

import com.example.nss.user.dto.request.AccessDecisionRequest;
import com.example.nss.user.dto.response.AccessRequestPageResponse;
import com.example.nss.user.dto.response.AccessRequestStatusResponse;
import com.example.nss.user.service.AccessRequestService;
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

  @GetMapping
  public AccessRequestPageResponse list(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return service.pending(page, size);
  }

  @PostMapping("/{requestId}/decision")
  public ResponseEntity<AccessRequestStatusResponse> decide(
      @PathVariable UUID requestId,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @RequestHeader("X-Step-Up-Proof") String stepUpProof,
      @Valid @RequestBody AccessDecisionRequest input) {
    var result =
        service.decide(requestId, input, idempotencyKey, stepUpProof);
    return ResponseEntity.ok(result);
  }
}
