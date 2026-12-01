package com.example.nss.user.service;

import com.example.nss.shared.security.token.SecureRandomTokenGenerator;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.example.nss.user.entity.AccessRequestCommand;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import com.example.nss.user.repository.AccessRequestRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccessRequestServiceTest {
  @Mock AccessRequestRepository repository;

  @Test
  void submitPersistsRequestTokenAndOutboxEvent() {
    when(repository.rejectionRetrySeconds("ana@example.test")).thenReturn(null);
    when(repository.recentVerifiedRequestCount("ana@example.test")).thenReturn(0L);
    AccessRequestService service = service();
    var submission =
        service.submit(
            new AccessRequestCommand(
                "Ana Silva",
                "ANA@EXAMPLE.TEST",
                "Justificativa suficientemente longa",
                "USUARIO_COMUM"));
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

  private AccessRequestService service() {
    var service = new AccessRequestService(repository, new SecureRandomTokenGenerator());
    ReflectionTestUtils.setField(service, "outboxPayloadSecret", "unit-test-outbox-key");
    return service;
  }
}
