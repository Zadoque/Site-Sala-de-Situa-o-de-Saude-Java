package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.example.nss.user.entity.AccessRequestCommand;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccessRequestServiceTest {
  @Mock JdbcTemplate jdbc;

  @Test
  void submitPersistsRequestTokenAndOutboxEvent() {
    when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
    AccessRequestService service = service();
    var submission = service.submit(new AccessRequestCommand("Ana Silva", "ANA@EXAMPLE.TEST", "Justificativa suficientemente longa", "USUARIO_COMUM"));
    assertEquals(16, submission.protocol().length());
    assertEquals(43, submission.trackingSecret().length());
    org.mockito.Mockito.verify(jdbc, org.mockito.Mockito.times(5)).update(anyString(), any(Object[].class));
  }

  @Test
  void rejectsUnknownVerificationToken() {
    when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), anyString())).thenReturn(List.of());
    AccessRequestService service = service();
    assertThrows(AccessVerificationExpiredException.class, () -> service.verify("invalid"));
  }

  private AccessRequestService service() {
    var service = new AccessRequestService(jdbc, new SecureRandomTokenGenerator());
    ReflectionTestUtils.setField(service, "outboxPayloadSecret", "unit-test-outbox-key");
    return service;
  }
}
