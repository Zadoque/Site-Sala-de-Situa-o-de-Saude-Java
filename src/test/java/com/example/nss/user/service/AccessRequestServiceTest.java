package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.example.nss.shared.exception.RateLimitExceededException;
import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.shared.security.token.SecureRandomTokenGenerator;
import com.example.nss.user.dto.request.AccessDecisionRequest;
import com.example.nss.user.dto.request.AccessRequestRequest;
import com.example.nss.user.entity.AccessRequestStatus;
import com.example.nss.user.entity.User;
import com.example.nss.user.exception.AccessRequestTrackingNotFoundException;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import com.example.nss.user.exception.StepUpRequiredException;
import com.example.nss.user.repository.AccessRequestRepository;
import com.example.nss.user.repository.AccessRequestRepository.TrackingRow;
import com.example.nss.user.repository.AccessRequestRepository.VerificationRecipient;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccessRequestServiceTest {
  @Mock AccessRequestRepository repository;
  @Mock AuthRateLimiter rateLimiter;
  @Mock StepUpProofService stepUpProofs;
  @Mock UserService users;
  @Mock IdentityAuthorizationService identityAuthorization;

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void submitPersistsRequestTokenAndOutboxEvent() {
    when(repository.rejectionRetrySeconds("ana@example.test")).thenReturn(null);
    when(repository.recentVerifiedRequestCount("ana@example.test")).thenReturn(0L);
    AccessRequestService service = service();
    var submission =
        service.submit(
            new AccessRequestRequest(
                "Ana Silva",
                "ANA@EXAMPLE.TEST",
                "Justificativa suficientemente longa",
                "USUARIO_COMUM",
                true,
                true));
    assertEquals(16, submission.protocol().length());
    assertEquals(43, submission.trackingSecret().length());
    org.mockito.Mockito.verify(repository)
        .saveSubmission(
            any(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            anyString(),
            any(),
            anyString(),
            anyString());
  }

  @Test
  void rejectsUnknownVerificationToken() {
    when(repository.lockVerificationSubject(anyString())).thenReturn(Optional.empty());
    AccessRequestService service = service();
    assertThrows(AccessVerificationExpiredException.class, () -> service.verify("invalid"));
  }

  @Test
  void limitsDirectVerificationResendsBeforeRepositoryAccess() {
    doThrow(new RateLimitExceededException(60L))
        .when(rateLimiter)
        .registerAccessRequestResend("NSS-123456789012");

    assertThrows(
        RateLimitExceededException.class, () -> service().resendVerification("NSS-123456789012"));

    org.mockito.Mockito.verifyNoInteractions(repository);
  }

  @Test
  void directDecisionRequiresAdministrativeAuthenticationBeforeRepositoryAccess() {
    assertThrows(
        AccessDeniedException.class,
        () ->
            service()
                .decide(
                    UUID.randomUUID(),
                    new AccessDecisionRequest("REJECT", "reason", null),
                    UUID.randomUUID().toString(),
                    "proof"));
    org.mockito.Mockito.verifyNoInteractions(repository, stepUpProofs);
  }

  @Test
  void directDecisionRequiresStepUpBeforeRepositoryAccess() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
    User actor = new User();
    actor.setId(1L);
    when(users.entityByEmail("reviewer@nss.test")).thenReturn(actor);
    doThrow(new StepUpRequiredException()).when(stepUpProofs).requireValid("proof", actor);

    assertThrows(
        StepUpRequiredException.class,
        () ->
            service()
                .decide(
                    UUID.randomUUID(),
                    new AccessDecisionRequest("REJECT", "reason", null),
                    UUID.randomUUID().toString(),
                    "proof"));
    org.mockito.Mockito.verifyNoInteractions(repository);
    org.mockito.Mockito.verifyNoInteractions(identityAuthorization);
  }

  @Test
  void decisionMailJsonEscapesAllControlCharacters() throws Exception {
    UUID requestId = UUID.randomUUID();
    String reason = "linha 1\r\n\t\u0001fim";
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
    User actor = new User();
    actor.setId(1L);
    when(users.entityByEmail("reviewer@nss.test")).thenReturn(actor);
    when(repository.findRecipient(requestId)).thenReturn("applicant@nss.test");
    when(repository.claimDecision(anyString(), anyString(), any(), anyString())).thenReturn(true);
    when(repository.updateDecision(requestId, "REJECTED", "REJECT", reason)).thenReturn(1);
    when(repository.findStatus(requestId))
        .thenReturn(new AccessRequestStatus(requestId, "REJECTED", Instant.now(), null));

    service()
        .decide(
            requestId,
            new AccessDecisionRequest("REJECT", reason, null),
            UUID.randomUUID().toString(),
            "proof");

    var payload = org.mockito.ArgumentCaptor.forClass(String.class);
    org.mockito.Mockito.verify(repository)
        .enqueueDecision(
            eq(requestId), eq("ACCESS_DENIED"), eq("applicant@nss.test"), payload.capture());
    var json =
        new com.fasterxml.jackson.databind.ObjectMapper()
            .readTree("{\"values\":{" + payload.getValue() + "}}");
    assertEquals(reason, json.path("values").path("reason").asText());
  }

  @Test
  void pendingRejectsInvalidBoundsBeforeRepositoryAccessAndMapsValidPage() {
    var service = service();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
    for (int[] bounds : new int[][] {{-1, 1}, {0, 0}, {0, 21}}) {
      assertThrows(IllegalArgumentException.class, () -> service.pending(bounds[0], bounds[1]));
    }
    org.mockito.Mockito.verifyNoInteractions(repository);

    when(repository.countPending()).thenReturn(0L);
    when(repository.findPending(0, 20)).thenReturn(java.util.List.of());
    var page = service.pending(0, 20);
    assertEquals(0L, page.totalElements());
    assertEquals(0, page.totalPages());
  }

  @Test
  void pendingRejectsNonAdministrativeActorBeforeRepositoryAccess() {
    var service = service();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("agent@nss.test", "n/a", "ROLE_AGENTE_EPIDEMIOLOGICO"));

    assertThrows(AccessDeniedException.class, () -> service.pending(0, 20));
    org.mockito.Mockito.verifyNoInteractions(repository);
  }

  @Test
  void submissionEnforcesBothRetryPoliciesBeforePersisting() {
    var service = service();
    when(repository.rejectionRetrySeconds("rejected@example.test")).thenReturn(120L);
    assertThrows(
        RateLimitExceededException.class, () -> service.submit(request("rejected@example.test")));
    when(repository.rejectionRetrySeconds("frequent@example.test")).thenReturn(null);
    when(repository.recentVerifiedRequestCount("frequent@example.test")).thenReturn(3L);
    assertThrows(
        RateLimitExceededException.class, () -> service.submit(request("frequent@example.test")));

    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .saveSubmission(
            any(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            anyString(),
            any(),
            anyString(),
            anyString());
  }

  @Test
  void trackingRejectsUnknownProtocolAndSecret() {
    when(repository.findTracking(anyString(), eq("NSS-123456789012"))).thenReturn(Optional.empty());
    assertThrows(
        AccessRequestTrackingNotFoundException.class,
        () -> service().tracking(" NSS-123456789012 ", "secret"));
  }

  @Test
  void trackingReturnsOnlyTheMatchingRequestStatus() {
    UUID requestId = UUID.randomUUID();
    Instant submittedAt = Instant.parse("2026-11-20T10:00:00Z");
    Instant verifiedAt = Instant.parse("2026-11-20T10:05:00Z");
    when(repository.findTracking(anyString(), eq("NSS-123456789012")))
        .thenReturn(Optional.of(new TrackingRow(requestId, "PENDING", submittedAt, verifiedAt)));

    var tracking = service().tracking(" NSS-123456789012 ", "secret");

    assertEquals(requestId, tracking.id());
    assertEquals("PENDING", tracking.status());
    assertEquals(submittedAt, tracking.createdAt());
    assertEquals(verifiedAt, tracking.emailVerifiedAt());
  }

  @Test
  void resendOfNonPendingRequestDoesNotCreateVerificationWork() {
    when(repository.lockPendingVerification("NSS-123456789012")).thenReturn(Optional.empty());

    service().resendVerification(" NSS-123456789012 ");

    org.mockito.Mockito.verify(rateLimiter).registerAccessRequestResend(" NSS-123456789012 ");
    org.mockito.Mockito.verify(repository).lockPendingVerification("NSS-123456789012");
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .revokeActiveVerificationTokens(any());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .enqueueVerification(any(), any(), anyString(), anyString(), anyString());
  }

  @Test
  void successfulVerificationConsumesTokenAndQueuesReview() {
    UUID requestId = UUID.randomUUID();
    when(repository.lockVerificationSubject(anyString()))
        .thenReturn(Optional.of(requestId.toString()));
    when(repository.markVerified(requestId)).thenReturn(1);
    when(repository.verificationRecipient(requestId))
        .thenReturn(new VerificationRecipient("applicant@nss.test", "NSS-123456789012"));

    service().verify("valid-token");

    org.mockito.Mockito.verify(repository).consumeVerificationToken(anyString());
    org.mockito.Mockito.verify(repository)
        .enqueueReview(requestId, "applicant@nss.test", "NSS-123456789012");
  }

  @Test
  void alreadyVerifiedRequestDoesNotConsumeTokenOrQueueReviewAgain() {
    UUID requestId = UUID.randomUUID();
    when(repository.lockVerificationSubject(anyString()))
        .thenReturn(Optional.of(requestId.toString()));
    when(repository.markVerified(requestId)).thenReturn(0);

    assertThrows(
        AccessVerificationExpiredException.class, () -> service().verify("replayed-token"));

    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .consumeVerificationToken(anyString());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .verificationRecipient(requestId);
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .enqueueReview(any(), anyString(), anyString());
  }

  @Test
  void unauthorizedExplicitAndRequestedRolesAreRejectedBeforeDecisionSideEffects() {
    for (boolean explicit : new boolean[] {true, false}) {
      UUID requestId = UUID.randomUUID();
      SecurityContextHolder.getContext()
          .setAuthentication(
              new TestingAuthenticationToken("reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
      User actor = new User();
      actor.setId(1L);
      when(users.entityByEmail("reviewer@nss.test")).thenReturn(actor);
      when(identityAuthorization.normalizeRole("ROLE_ADMIN")).thenReturn("ROLE_ADMIN");
      doThrow(new AccessDeniedException("role mutation denied"))
          .when(identityAuthorization)
          .authorizeRoleMutation(1L, "ROLE_ADMIN");
      if (!explicit)
        when(repository.desiredRoles(requestId)).thenReturn(java.util.List.of("ROLE_ADMIN"));

      var roles = explicit ? java.util.List.of("ROLE_ADMIN") : null;
      assertThrows(
          AccessDeniedException.class,
          () ->
              service()
                  .decide(
                      requestId,
                      new AccessDecisionRequest("APPROVE", "reason", roles),
                      UUID.randomUUID().toString(),
                      "proof"));

      org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).findRecipient(requestId);
      org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
          .claimDecision(anyString(), anyString(), any(), anyString());
      org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
          .updateDecision(any(), anyString(), anyString(), anyString());
      org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
          .assignRole(any(), anyString(), anyString());
      org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
          .enqueueDecision(any(), anyString(), anyString(), anyString());
      org.mockito.Mockito.clearInvocations(repository, users, identityAuthorization);
    }
  }

  private AccessRequestRequest request(String email) {
    return new AccessRequestRequest(
        "Test User", email, "Justificativa suficientemente longa", "USUARIO_COMUM", true, true);
  }

  private AccessRequestService service() {
    var service =
        new AccessRequestService(
            repository,
            new SecureRandomTokenGenerator(),
            rateLimiter,
            stepUpProofs,
            users,
            identityAuthorization,
            new com.example.nss.user.dto.mapper.AccessRequestMapper());
    ReflectionTestUtils.setField(service, "outboxPayloadSecret", "unit-test-outbox-key");
    return service;
  }
}
