package com.example.nss.user.controller;

import com.example.nss.user.dto.request.AccessRequestRequest;
import com.example.nss.user.dto.request.AccessVerificationRequest;
import com.example.nss.user.dto.response.AcceptedResponse;
import com.example.nss.user.entity.AccessRequestCommand;
import com.example.nss.user.entity.AccessRequestTracking;
import com.example.nss.user.service.AccessRequestService;
import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/access-requests")
@RequiredArgsConstructor
public class PublicAccessRequestController {
  private final AccessRequestService service;
  private final AuthRateLimiter rateLimiter;

  @PreAuthorize("permitAll()")
  @PostMapping
  public ResponseEntity<AcceptedResponse> submit(@Valid @RequestBody AccessRequestRequest input) {
    var submission =
        service.submit(
            new AccessRequestCommand(
                input.name(), input.email(), input.reason(), input.requestedRole()));
    return ResponseEntity.accepted()
        .body(
            new AcceptedResponse(
                true,
                "Solicitação recebida. Confirme o e-mail para entrar na fila de análise.",
                submission.protocol() + ":" + submission.trackingSecret()));
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/verify")
  public ResponseEntity<AcceptedResponse> verify(
      @Valid @RequestBody AccessVerificationRequest input) {
    service.verify(input.token());
    return ResponseEntity.ok(
        new AcceptedResponse(
            true, "E-mail confirmado. Solicitação encaminhada para análise.", null));
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/resend")
  public ResponseEntity<AcceptedResponse> resend(@RequestParam String protocol) {
    rateLimiter.registerAccessRequestResend(protocol);
    service.resendVerification(protocol);
    return ResponseEntity.accepted()
        .body(
            new AcceptedResponse(
                true,
                "Se a solicitação puder receber nova confirmação, um e-mail será enviado.",
                null));
  }

  @PreAuthorize("permitAll()")
  @GetMapping("/status")
  public ResponseEntity<AccessRequestTracking> status(
      @RequestParam String protocol, @RequestParam String secret) {
    return ResponseEntity.ok(service.tracking(protocol, secret));
  }
}
