package com.example.nss.shared.service;

import com.example.nss.shared.exception.MailDeliveryException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Serviço de envio de e-mails transacionais.
 *
 * <p>A credencial SMTP é fornecida exclusivamente pela configuração do ambiente. Tokens de convite
 * e senhas nunca devem ser registrados em logs.
 */
@Service
@Slf4j
public class MailService {

  private final JavaMailSender mailSender;
  private final EmailTemplateRenderer templateRenderer;

  public MailService(JavaMailSender mailSender) {
    this(mailSender, null);
  }

  @Autowired
  public MailService(JavaMailSender mailSender, EmailTemplateRenderer templateRenderer) {
    this.mailSender = mailSender;
    this.templateRenderer = templateRenderer;
  }

  @Value("${api.mail.from:}")
  private String from;

  public void sendText(String recipient, String subject, String body) {
    SimpleMailMessage message = new SimpleMailMessage();
    if (from != null && !from.isBlank()) {
      message.setFrom(from);
    }
    message.setTo(recipient);
    message.setSubject(subject);
    message.setText(body);
    mailSender.send(message);
  }

  public void sendTemplate(
      String recipient, EmailTemplateCatalog.Key key, Map<String, String> values) {
    EmailTemplateCatalog.Message template =
        templateRenderer == null
            ? EmailTemplateCatalog.render(key, values)
            : templateRenderer.render(key, values);
    try {
      var message = mailSender.createMimeMessage();
      var helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
      if (from != null && !from.isBlank()) helper.setFrom(from);
      helper.setTo(recipient);
      helper.setSubject(template.subject());
      helper.setText(template.plainText(), template.html());
      mailSender.send(message);
    } catch (jakarta.mail.MessagingException exception) {
      throw new MailDeliveryException(exception);
    }
  }

  public void sendTemplateRequired(
      String recipient, EmailTemplateCatalog.Key key, Map<String, String> values) {
    try {
      sendTemplate(recipient, key, values);
    } catch (RuntimeException exception) {
      log.warn("Falha ao entregar template transacional por e-mail", exception);
      throw new MailDeliveryException(exception);
    }
  }

  public void sendTemplateAfterCommit(
      String recipient, EmailTemplateCatalog.Key key, Map<String, String> values) {
    Runnable send =
        () -> {
          try {
            sendTemplate(recipient, key, values);
          } catch (RuntimeException exception) {
            log.warn("Falha ao enviar template transacional após commit", exception);
          }
        };
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      send.run();
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            send.run();
          }
        });
  }

  /** Sends synchronously so an authenticated administrative action can report delivery failure. */
  public void sendTextRequired(String recipient, String subject, String body) {
    try {
      sendText(recipient, subject, body);
    } catch (RuntimeException exception) {
      log.warn("Falha ao entregar notificação administrativa por e-mail", exception);
      throw new MailDeliveryException(exception);
    }
  }

  public void sendTextAfterCommit(String recipient, String subject, String body) {
    Runnable send =
        () -> {
          try {
            sendText(recipient, subject, body);
          } catch (RuntimeException exception) {
            // A mail outage must not roll back a committed user/invitation.
            // The pending token remains available for an operational retry.
            log.warn("Falha ao enviar notificação de e-mail após commit", exception);
          }
        };
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      send.run();
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            send.run();
          }
        });
  }
}
