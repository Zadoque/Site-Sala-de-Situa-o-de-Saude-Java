package com.example.nss.shared.exception;

import java.util.regex.Pattern;

/** Indicates that a notification could not be handed to the configured SMTP server. */
public class MailDeliveryException extends RuntimeException {
  private static final long serialVersionUID = 1L;
  private static final Pattern SMTP_RESPONSE =
      Pattern.compile("(?i)\\bSMTP\\b[^\\r\\n]{0,80}\\b5\\d\\d\\s+5\\.\\d+\\.\\d+");
  private static final Pattern SMTP_ENHANCED_RESPONSE =
      Pattern.compile("(?i)\\bSMTP\\b[^\\r\\n]{0,80}\\b5\\.\\d+\\.\\d+");
  private static final Pattern SMTP_EXCEPTION_CODE =
      Pattern.compile("(?<!\\d)5\\d\\d(?:\\.\\d+)?(?!\\d)");

  public MailDeliveryException(Throwable cause) {
    super("Não foi possível enviar o e-mail. Verifique a configuração SMTP.", cause);
  }

  public boolean isPermanentSmtpFailure() {
    for (Throwable current = this; current != null; current = current.getCause()) {
      String message = current.getMessage();
      boolean smtpException =
          current.getClass().getName().toUpperCase(java.util.Locale.ROOT).contains("SMTP");
      if (message != null
          && ((smtpException && SMTP_EXCEPTION_CODE.matcher(message).find())
              || SMTP_RESPONSE.matcher(message).find()
              || SMTP_ENHANCED_RESPONSE.matcher(message).find())) return true;
    }
    return false;
  }
}
