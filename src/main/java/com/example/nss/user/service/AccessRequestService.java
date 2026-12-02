package com.example.nss.user.service;

import com.example.nss.shared.exception.RateLimitExceededException;
import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.shared.security.token.TokenGenerator;
import com.example.nss.user.dto.mapper.AccessRequestMapper;
import com.example.nss.user.dto.request.AccessDecisionRequest;
import com.example.nss.user.dto.request.AccessRequestRequest;
import com.example.nss.user.dto.response.AccessRequestPageResponse;
import com.example.nss.user.dto.response.AccessRequestStatusResponse;
import com.example.nss.user.dto.response.AccessRequestSubmission;
import com.example.nss.user.dto.response.AccessRequestTracking;
import com.example.nss.user.entity.AccessRequestStatus;
import com.example.nss.user.entity.User;
import com.example.nss.user.exception.AccessRequestTrackingNotFoundException;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import com.example.nss.user.repository.AccessRequestRepository;
import com.fasterxml.jackson.core.io.JsonStringEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccessRequestService {
  private final AccessRequestRepository repository;
  private final TokenGenerator tokenGenerator;
  private final AuthRateLimiter rateLimiter;
  private final StepUpProofService stepUpProofs;
  private final UserService users;
  private final IdentityAuthorizationService identityAuthorization;
  private final AccessRequestMapper mapper;

  @Value("${nss.outbox.payload-secret}")
  private String outboxPayloadSecret;

  @Transactional
  public AccessRequestSubmission submit(AccessRequestRequest input) {
    UUID requestId = UUID.randomUUID();
    String protocol =
        "NSS-" + requestId.toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    String email = input.email().trim().toLowerCase(java.util.Locale.ROOT);
    enforceSubmissionPolicy(email);
    String rawToken = newToken();
    String trackingSecret = newToken();
    UUID tokenId = UUID.randomUUID();
    String tokenHash = sha256(rawToken);
    repository.saveSubmission(
        requestId,
        protocol,
        email,
        input.name().trim(),
        input.reason().trim(),
        input.requestedRole().trim(),
        tokenId,
        tokenHash,
        UUID.randomUUID(),
        sha256(trackingSecret),
        com.example.nss.shared.service.OutboxPayloadCrypto.encrypt(outboxPayloadSecret, rawToken));
    return new AccessRequestSubmission(protocol, trackingSecret);
  }

  private void enforceSubmissionPolicy(String email) {
    Long rejectedRetry = repository.rejectionRetrySeconds(email);
    if (rejectedRetry != null) throw new RateLimitExceededException(rejectedRetry);
    if (repository.recentVerifiedRequestCount(email) >= 3)
      throw new RateLimitExceededException(30L * 24 * 60 * 60);
  }

  @Transactional(readOnly = true)
  public AccessRequestTracking tracking(String protocol, String secret) {
    var row = repository.findTracking(sha256(secret), protocol.trim());
    if (row.isEmpty()) throw new AccessRequestTrackingNotFoundException();
    var value = row.get();
    return new AccessRequestTracking(
        value.id(), value.status(), value.submittedAt(), value.verifiedAt());
  }

  @Transactional
  public void verify(String rawToken) {
    String hash = sha256(rawToken);
    String subject =
        repository
            .lockVerificationSubject(hash)
            .orElseThrow(AccessVerificationExpiredException::new);
    UUID requestId = UUID.fromString(subject);
    int updated = repository.markVerified(requestId);
    if (updated != 1) throw new AccessVerificationExpiredException();
    repository.consumeVerificationToken(hash);
    var request = repository.verificationRecipient(requestId);
    repository.enqueueReview(requestId, request.email(), jsonValue(request.protocol()));
  }

  @Transactional
  public void resendVerification(String protocol) {
    rateLimiter.registerAccessRequestResend(protocol);
    var pending = repository.lockPendingVerification(protocol.trim());
    if (pending.isEmpty()) return;
    var request = pending.get();
    String rawToken = newToken();
    UUID tokenId = UUID.randomUUID();
    repository.revokeActiveVerificationTokens(request.id());
    repository.enqueueVerification(
        request.id(),
        tokenId,
        request.email(),
        sha256(rawToken),
        com.example.nss.shared.service.OutboxPayloadCrypto.encrypt(outboxPayloadSecret, rawToken));
  }

  private String newToken() {
    byte[] bytes = new byte[32];
    tokenGenerator.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  @Transactional(readOnly = true)
  public AccessRequestPageResponse pending(int page, int size) {
    requireAdministrativeUser();
    if (page < 0 || size < 1 || size > 20) {
      throw new IllegalArgumentException("page deve ser >= 0 e size deve estar entre 1 e 20");
    }
    long total = repository.countPending();
    List<AccessRequestStatus> items = repository.findPending(page, size);
    return mapper.toPageResponse(items, page, size, total);
  }

  @Transactional
  public AccessRequestStatusResponse decide(
      UUID requestId, AccessDecisionRequest input, String idempotencyKey, String stepUpProof) {
    Authentication authentication = requireAdministrativeUser();
    String principal = authentication.getName();
    User actor = users.entityByEmail(principal);
    stepUpProofs.requireValid(stepUpProof, actor);
    String decision = input.decision().trim().toUpperCase(java.util.Locale.ROOT);
    if (!decision.equals("APPROVE") && !decision.equals("REJECT")) {
      throw new IllegalArgumentException("decision deve ser APPROVE ou REJECT");
    }
    List<String> effectiveRoles =
        decision.equals("APPROVE")
            ? (input.targetRoles() == null || input.targetRoles().isEmpty()
                    ? repository.desiredRoles(requestId)
                    : input.targetRoles())
                .stream().map(identityAuthorization::normalizeRole).toList()
            : List.of();
    effectiveRoles.forEach(
        role -> identityAuthorization.authorizeRoleMutation(actor.getId(), role));
    UUID key;
    try {
      key = UUID.fromString(idempotencyKey);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("Idempotency-Key deve ser UUID", exception);
    }
    String route = "POST:/api/v1/access-requests/" + requestId + "/decision";
    String recipient = repository.findRecipient(requestId);
    boolean claimed =
        repository.claimDecision(
            principal,
            route,
            key,
            sha256(input.decision() + "\u0000" + input.reason() + "\u0000" + input.targetRoles()));
    if (!claimed) return mapper.toStatusResponse(repository.findStatus(requestId));
    String status = decision.equals("APPROVE") ? "APPROVED" : "REJECTED";
    int changed = repository.updateDecision(requestId, status, decision, input.reason());
    if (changed != 1)
      throw new org.springframework.dao.DataIntegrityViolationException(
          "Solicitação já decidida ou inexistente");
    repository.extendTrackingTokens(requestId);
    if (decision.equals("APPROVE")) {
      repository.linkExistingUser(requestId);
      effectiveRoles.forEach(role -> repository.assignRole(requestId, role, principal));
    }
    String templateKey = decision.equals("APPROVE") ? "ACCESS_APPROVED" : "ACCESS_DENIED";
    String values =
        decision.equals("APPROVE")
            ? "\"roles\":\""
                + jsonValue(String.join(", ", effectiveRoles))
                + "\",\"status\":\"APPROVED\""
            : "\"reason\":\"" + jsonValue(input.reason()) + "\",\"status\":\"REJECTED\"";
    repository.enqueueDecision(requestId, templateKey, recipient, values);
    repository.completeDecision(principal, route, key);
    repository.auditDecision(requestId, decision);
    return mapper.toStatusResponse(repository.findStatus(requestId));
  }

  private Authentication requireAdministrativeUser() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken
        || authentication.getAuthorities().stream()
            .noneMatch(
                authority ->
                    java.util.Set.of("ROLE_ADMIN", "ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL")
                        .contains(authority.getAuthority()))) {
      throw new AccessDeniedException("Papel administrativo obrigatório");
    }
    return authentication;
  }

  private String sha256(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponível", exception);
    }
  }

  private String jsonValue(String value) {
    return new String(JsonStringEncoder.getInstance().quoteAsString(value == null ? "" : value));
  }
}
