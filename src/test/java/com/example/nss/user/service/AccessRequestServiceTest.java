package com.example.nss.user.service;

import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.shared.security.token.SecureRandomTokenGenerator;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.example.nss.user.dto.request.AccessRequestRequest;
import com.example.nss.user.dto.request.AccessDecisionRequest;
import com.example.nss.user.entity.AccessRequestStatus;
import com.example.nss.user.entity.User;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import com.example.nss.user.exception.StepUpRequiredException;
import com.example.nss.shared.exception.RateLimitExceededException;
import com.example.nss.user.repository.AccessRequestRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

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
        RateLimitExceededException.class,
        () -> service().resendVerification("NSS-123456789012"));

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
            new TestingAuthenticationToken(
                "reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
    User actor = new User();
    actor.setId(1L);
    when(users.entityByEmail("reviewer@nss.test")).thenReturn(actor);
    doThrow(new StepUpRequiredException())
        .when(stepUpProofs)
        .requireValid("proof", actor);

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
            new TestingAuthenticationToken(
                "reviewer@nss.test", "n/a", "ROLE_CHEFE_GERAL"));
    User actor = new User();
    actor.setId(1L);
    when(users.entityByEmail("reviewer@nss.test")).thenReturn(actor);
    when(repository.findRecipient(requestId)).thenReturn("applicant@nss.test");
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
