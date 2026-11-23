package com.example.nss.shared.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.nss.shared.exception.MailDeliveryException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class OutboxWorkerTest {
  @Mock JdbcTemplate jdbc;
  @Mock MailService mail;

  @Test
  void doesNothingWhenThereAreNoDueMessages() {
    when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class))).thenReturn(List.of());
    new OutboxWorker(jdbc, mail, new ObjectMapper()).deliver();
    verify(jdbc).query(anyString(), any(org.springframework.jdbc.core.RowMapper.class));
  }

  @Test
  void usesTheContractedRetrySchedule() {
    var worker = new OutboxWorker(jdbc, mail, new ObjectMapper());
    assertEquals(1, worker.retryDelayMinutes(1));
    assertEquals(5, worker.retryDelayMinutes(2));
    assertEquals(15, worker.retryDelayMinutes(3));
    assertEquals(60, worker.retryDelayMinutes(4));
    assertEquals(240, worker.retryDelayMinutes(5));
    assertEquals(720, worker.retryDelayMinutes(6));
  }

  @Test
  void classifiesOnlyPermanentSmtpStatuses() {
    assertTrue(new MailDeliveryException(new RuntimeException("SMTP 5.1.1 recipient rejected")).isPermanentSmtpFailure());
    assertFalse(new MailDeliveryException(new RuntimeException("SMTP 450 4.2.0 temporary failure")).isPermanentSmtpFailure());
    assertFalse(new MailDeliveryException(new RuntimeException("HTTP 500 proxy failure")).isPermanentSmtpFailure());
    assertFalse(new MailDeliveryException(new RuntimeException("SMTP connection failed after 500 ms")).isPermanentSmtpFailure());
  }
}
