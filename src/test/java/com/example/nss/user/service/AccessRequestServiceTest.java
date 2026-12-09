package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.example.nss.shared.exception.RateLimitExceededException;
import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.shared.security.token.SecureRandomTokenGenerator;
import com.example.nss.user.dto.mapper.AccessRequestMapper;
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
import com.example.nss.user.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccessRequestServiceTest {
  private static final AccessRequestMapper MAPPER = Mappers.getMapper(AccessRequestMapper.class);

  @Mock AccessRequestRepository repository;
  @Mock AuthRateLimiter rateLimiter;
  @Mock StepUpProofService stepUpProofs;
  @Mock UserService users;
  @Mock IdentityAuthorizationService identityAuthorization;
  @Mock UserRepository userRepository;
  @Mock FirstAccessService firstAccess;

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @BeforeEach
  void claimFreshPublicSubmissionByDefault() {
    lenient()
        .when(repository.claimPublicSubmission(anyString(), any(), anyString()))
        .thenReturn(true);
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
                List.of("map.human.view"),
                true,
                true),
            "9a8a5410-4629-4d37-8a9d-7410e0acd327");
    assertEquals(16, submission.protocol().length());
    assertEquals(43, submission.trackingSecret().length());
    org.mockito.Mockito.verify(repository)
        .saveSubmission(
            any(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyList(),
            any(),
            anyString(),
            any(),
            anyString(),
            anyString());
    org.mockito.Mockito.verify(repository)
        .completePublicSubmission(
            anyString(),
            eq(UUID.fromString("9a8a5410-4629-4d37-8a9d-7410e0acd327")),
            eq(submission.protocol()),
            anyString());
  }

  @Test
  void exactPublicSubmissionReplayReturnsSameEncryptedTrackingSecretWithoutResubmitting() {
    UUID key = UUID.fromString("27d9c1d1-e351-46b8-99c5-f3205b48f643");
    when(repository.claimPublicSubmission(anyString(), eq(key), anyString())).thenReturn(false);
    when(repository.publicSubmissionReplay(anyString(), eq(key)))
        .thenReturn(
            new AccessRequestRepository.PublicSubmissionReplay(
                "NSS-REPLAY",
                com.example.nss.shared.service.OutboxPayloadCrypto.encrypt(
                    "unit-test-outbox-key", "same-tracking-secret")));

    var submission = service().submit(request("ana@example.test"), key.toString());

    assertEquals("NSS-REPLAY", submission.protocol());
    assertEquals("same-tracking-secret", submission.trackingSecret());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .saveSubmission(
            any(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyList(),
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
    when(repository.updateDecision(requestId, "REJECTED", "REJECT", reason, List.of()))
        .thenReturn(1);
    when(repository.findStatus(requestId))
        .thenReturn(
            new AccessRequestStatus(
                requestId,
                "REJECTED",
                Instant.now(),
                null,
                "Ana",
                "ana@example.test",
                "reason longer than twenty characters",
                List.of(),
                List.of()));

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
        RateLimitExceededException.class,
        () -> service.submit(request("rejected@example.test"), UUID.randomUUID().toString()));
    when(repository.rejectionRetrySeconds("frequent@example.test")).thenReturn(null);
    when(repository.recentVerifiedRequestCount("frequent@example.test")).thenReturn(3L);
    assertThrows(
        RateLimitExceededException.class,
        () -> service.submit(request("frequent@example.test"), UUID.randomUUID().toString()));

    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .saveSubmission(
            any(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyList(),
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
  void approvalCannotGrantPermissionThatWasNotRequested() {
    UUID requestId = UUID.randomUUID();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
    User actor = new User();
    actor.setId(1L);
    when(users.entityByEmail("reviewer@nss.test")).thenReturn(actor);
    when(repository.requestedPermissions(requestId)).thenReturn(List.of("map.human.view"));

    assertThrows(
        IllegalArgumentException.class,
        () ->
            service()
                .decide(
                    requestId,
                    new AccessDecisionRequest("APPROVE", "reason", List.of("map.animal.view")),
                    UUID.randomUUID().toString(),
                    "proof"));

    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).findRecipient(requestId);
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .claimDecision(anyString(), anyString(), any(), anyString());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .updateDecision(any(), anyString(), anyString(), anyString(), anyList());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .assignRole(any(), anyString(), anyString());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .enqueueDecision(any(), anyString(), anyString(), anyString());
  }

  @Test
  void approvesRequestCreatesApplicantAssignsPermissionsAndIssuesFirstAccess() {
    UUID requestId = UUID.randomUUID();
    UUID key = UUID.randomUUID();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
    User actor = new User();
    actor.setId(1L);
    User applicant = new User();
    applicant.setId(2L);
    when(users.entityByEmail("reviewer@nss.test")).thenReturn(actor);
    when(repository.requestedPermissions(requestId))
        .thenReturn(List.of("map.human.view", "map.animal.view"));
    when(repository.findRecipient(requestId)).thenReturn("applicant@nss.test");
    when(repository.claimDecision(anyString(), anyString(), eq(key), anyString())).thenReturn(true);
    when(repository.updateDecision(
            requestId,
            "APPROVED",
            "APPROVE",
            "approved",
            List.of("map.human.view", "map.animal.view")))
        .thenReturn(1);
    when(userRepository.findByEmailIgnoreCase("applicant@nss.test")).thenReturn(Optional.empty());
    when(userRepository.saveAndFlush(any(User.class))).thenReturn(applicant);
    when(repository.findStatus(requestId))
        .thenReturn(
            new AccessRequestStatus(
                requestId,
                "APPROVED",
                Instant.now(),
                Instant.now(),
                "Applicant",
                "applicant@nss.test",
                "reason long enough",
                List.of("map.human.view", "map.animal.view"),
                List.of("map.human.view", "map.animal.view")));

    var result =
        service()
            .decide(
                requestId,
                new AccessDecisionRequest(
                    " approve ",
                    "approved",
                    List.of("MAP.HUMAN.VIEW", "map.human.view", "map.animal.view")),
                key.toString(),
                "proof");

    assertEquals("APPROVED", result.status());
    org.mockito.Mockito.verify(repository).linkUser(requestId, applicant.getId());
    org.mockito.Mockito.verify(repository)
        .assignRole(requestId, "USUARIO_COMUM", "reviewer@nss.test");
    org.mockito.Mockito.verify(repository)
        .assignGrant(requestId, "map.human.view", "reviewer@nss.test", "approved");
    org.mockito.Mockito.verify(repository)
        .assignGrant(requestId, "map.animal.view", "reviewer@nss.test", "approved");
    org.mockito.Mockito.verify(firstAccess).issueForAdmin(applicant);
    org.mockito.Mockito.verify(repository).completeDecision(anyString(), anyString(), eq(key));
    org.mockito.Mockito.verify(repository).auditDecision(requestId, "APPROVE");
  }

  @Test
  void rejectsUnsupportedDecisionAndMalformedIdempotencyKey() {
    UUID requestId = UUID.randomUUID();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
    User actor = new User();
    when(users.entityByEmail("reviewer@nss.test")).thenReturn(actor);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service()
                .decide(
                    requestId, new AccessDecisionRequest("maybe", "reason", null), "bad", "proof"));
    when(repository.requestedPermissions(requestId)).thenReturn(List.of());
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service()
                .decide(
                    requestId,
                    new AccessDecisionRequest("approve", "reason", null),
                    "bad",
                    "proof"));
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).findRecipient(requestId);
  }

  private AccessRequestRequest request(String email) {
    return new AccessRequestRequest(
        "Test User",
        email,
        "Justificativa suficientemente longa",
        List.of("map.human.view"),
        true,
        true);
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
            MAPPER,
            userRepository,
            firstAccess);
    ReflectionTestUtils.setField(service, "outboxPayloadSecret", "unit-test-outbox-key");
    return service;
  }
}
