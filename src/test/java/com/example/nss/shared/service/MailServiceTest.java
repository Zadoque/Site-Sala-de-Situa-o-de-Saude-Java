package com.example.nss.shared.service;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.example.nss.shared.exception.MailDeliveryException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

class MailServiceTest {
  @Test
  void sendsConfiguredTextMessage() {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    MailService service = new MailService(sender);
    ReflectionTestUtils.setField(service, "from", "nss@example.com");

    service.sendText("user@example.com", "Subject", "Body");

    ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(sender).send(captor.capture());
    org.junit.jupiter.api.Assertions.assertTrue(matches(captor.getValue()));
  }

  @Test
  void omitsBlankSenderAddress() {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    MailService service = new MailService(sender);
    ReflectionTestUtils.setField(service, "from", " ");

    service.sendText("user@example.com", "Subject", "Body");

    ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(sender).send(captor.capture());
    org.junit.jupiter.api.Assertions.assertNull(captor.getValue().getFrom());
  }

  @Test
  void sendsNormativeTemplateAsMultipartHtmlAndPlainText() throws Exception {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    MimeMessage mime = new MimeMessage(Session.getInstance(new Properties()));
    org.mockito.Mockito.when(sender.createMimeMessage()).thenReturn(mime);
    MailService service = new MailService(sender);
    ReflectionTestUtils.setField(service, "from", "nss@example.com");

    service.sendTemplate(
        "user@example.com",
        EmailTemplateCatalog.Key.VET_NOTIFICATION_RECEIPT,
        Map.of("protocol", "NSS-VET-1", "clinic", "Clínica NSS", "status", "RECEIVED"));

    verify(sender).send(mime);
    var wire = new java.io.ByteArrayOutputStream();
    mime.writeTo(wire);
    org.junit.jupiter.api.Assertions.assertTrue(
        wire.toString(java.nio.charset.StandardCharsets.UTF_8).contains("NSS-VET-1"));
    org.junit.jupiter.api.Assertions.assertEquals(
        "Recibo de notificação veterinária", mime.getSubject());
  }

  @Test
  void sendsOnlyAfterTheCurrentTransactionCommits() {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    MailService service = new MailService(sender);
    TransactionSynchronizationManager.initSynchronization();

    try {
      service.sendTextAfterCommit("user@example.com", "Subject", "Body");
      org.mockito.Mockito.verifyNoInteractions(sender);

      TransactionSynchronizationUtils.invokeAfterCommit(
          TransactionSynchronizationManager.getSynchronizations());

      verify(sender).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void sendsTextImmediatelyWhenNoTransactionIsActive() {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);

    new MailService(sender).sendTextAfterCommit("user@example.com", "Subject", "Body");

    verify(sender).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
  }

  @Test
  void sendsTemplateAfterCommitAndSwallowsTransportFailure() {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    MimeMessage mime = new MimeMessage(Session.getInstance(new Properties()));
    org.mockito.Mockito.when(sender.createMimeMessage()).thenReturn(mime);
    MailService service = new MailService(sender);
    TransactionSynchronizationManager.initSynchronization();
    try {
      service.sendTemplateAfterCommit(
          "user@example.com",
          EmailTemplateCatalog.Key.ACCESS_APPROVED,
          Map.of("permissions", "map.view"));
      org.mockito.Mockito.verifyNoInteractions(sender);
      TransactionSynchronizationUtils.invokeAfterCommit(
          TransactionSynchronizationManager.getSynchronizations());
      verify(sender).send(mime);

      doThrow(new RuntimeException("transport failed"))
          .when(sender)
          .send(org.mockito.ArgumentMatchers.any(MimeMessage.class));
      service.sendTemplateAfterCommit(
          "user@example.com",
          EmailTemplateCatalog.Key.ACCESS_APPROVED,
          Map.of("permissions", "map.view"));
      TransactionSynchronizationUtils.invokeAfterCommit(
          TransactionSynchronizationManager.getSynchronizations());
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void sendsTemplateImmediatelyAndWrapsRequiredDeliveryFailure() {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    MimeMessage mime = new MimeMessage(Session.getInstance(new Properties()));
    org.mockito.Mockito.when(sender.createMimeMessage()).thenReturn(mime);
    MailService service = new MailService(sender);
    service.sendTemplateAfterCommit(
        "user@example.com",
        EmailTemplateCatalog.Key.ACCESS_APPROVED,
        Map.of("permissions", "map.view"));
    verify(sender).send(mime);

    doThrow(new RuntimeException("smtp details"))
        .when(sender)
        .send(org.mockito.ArgumentMatchers.any(MimeMessage.class));
    org.junit.jupiter.api.Assertions.assertThrows(
        MailDeliveryException.class,
        () ->
            service.sendTemplateRequired(
                "user@example.com",
                EmailTemplateCatalog.Key.ACCESS_APPROVED,
                Map.of("permissions", "map.view")));
  }

  @Test
  void wrapsMimeMessageConstructionFailureWithoutLeakingDetails() throws Exception {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    MimeMessage mime =
        new MimeMessage(Session.getInstance(new Properties())) {
          @Override
          public void setContent(jakarta.mail.Multipart multipart)
              throws jakarta.mail.MessagingException {
            throw new jakarta.mail.MessagingException("transport internals");
          }
        };
    org.mockito.Mockito.when(sender.createMimeMessage()).thenReturn(mime);

    MailDeliveryException exception =
        org.junit.jupiter.api.Assertions.assertThrows(
            MailDeliveryException.class,
            () ->
                new MailService(sender)
                    .sendTemplate(
                        "user@example.com",
                        EmailTemplateCatalog.Key.ACCESS_REQUEST_RECEIVED,
                        Map.of("protocol", "NSS-123")));

    org.junit.jupiter.api.Assertions.assertEquals(
        "Não foi possível enviar o e-mail. Verifique a configuração SMTP.", exception.getMessage());
  }

  @Test
  void swallowsTextDeliveryFailureAfterCommit() {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    doThrow(new RuntimeException("smtp internals"))
        .when(sender)
        .send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));

    org.junit.jupiter.api.Assertions.assertDoesNotThrow(
        () -> new MailService(sender).sendTextAfterCommit("user@example.com", "Subject", "Body"));
  }

  @Test
  void reportsRequiredDeliveryFailureWithoutExposingTransportDetails() {
    JavaMailSender sender = org.mockito.Mockito.mock(JavaMailSender.class);
    MailService service = new MailService(sender);
    doThrow(new RuntimeException("smtp credential details"))
        .when(sender)
        .send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));

    MailDeliveryException exception =
        org.junit.jupiter.api.Assertions.assertThrows(
            MailDeliveryException.class,
            () -> service.sendTextRequired("user@example.com", "Subject", "Body"));

    org.junit.jupiter.api.Assertions.assertEquals(
        "Não foi possível enviar o e-mail. Verifique a configuração SMTP.", exception.getMessage());
  }

  private static boolean matches(SimpleMailMessage message) {
    return message.getFrom().equals("nss@example.com")
        && message.getTo()[0].equals("user@example.com")
        && message.getSubject().equals("Subject")
        && message.getText().equals("Body");
  }
}
