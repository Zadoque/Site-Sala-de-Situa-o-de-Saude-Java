package com.example.nss.shared.service;

import java.net.URI;
import java.util.Map;
import java.util.Set;

/** Normative transactional e-mail catalog. Values are escaped before entering HTML. */
public final class EmailTemplateCatalog {
  private EmailTemplateCatalog() {}

  public enum Key {
    INVITATION,
    PASSWORD_RESET,
    VERIFY_EMAIL,
    ACCESS_REQUEST_RECEIVED,
    ACCESS_REQUEST_REVIEW,
    ACCESS_APPROVED,
    ACCESS_DENIED,
    BULLETIN_PENDING_REVIEW,
    FILE_RECEIVED,
    VET_NOTIFICATION_RECEIPT,
    VET_NOTIFICATION_REVIEW
  }

  public record Message(String subject, String plainText, String html) {}

  public static Message render(Key key, Map<String, String> values) {
    return render(key, values, Set.of());
  }

  @SuppressWarnings("PMD.ExhaustiveSwitchHasDefault")
  static Message render(Key key, Map<String, String> values, Set<String> allowedOrigins) {
    String actionUrl = secureUrl(values.get("actionUrl"), allowedOrigins);
    String title;
    String body;
    switch (key) {
      case INVITATION -> {
        title = "Convite para o NSS";
        body =
            "Você recebeu um convite para "
                + value(values, "organization")
                + ". Tipo: "
                + value(values, "invitationType")
                + ". O link expira em 72 horas.";
      }
      case PASSWORD_RESET -> {
        title = "Redefinição de senha do NSS";
        body =
            "Use o link de uso único para redefinir sua senha. Ele expira em 1 hora. "
                + "Se você não solicitou esta ação, ignore esta mensagem.";
      }
      case VERIFY_EMAIL -> {
        title = "Confirmação de e-mail da solicitação NSS";
        body =
            "Confirme seu e-mail para encaminhar sua solicitação. O link expira em 24 horas. "
                + "Protocolo: "
                + value(values, "protocol")
                + ".";
      }
      case ACCESS_REQUEST_RECEIVED -> {
        title = "Solicitação de acesso recebida";
        body =
            "Uma solicitação de acesso foi confirmada. Protocolo: "
                + value(values, "protocol")
                + ".";
      }
      case ACCESS_REQUEST_REVIEW -> {
        title = "Atualização da solicitação de acesso";
        body =
            "Sua solicitação foi encaminhada para análise. Status: "
                + value(values, "status")
                + ".";
      }
      case ACCESS_APPROVED -> {
        title = "Solicitação de acesso aprovada";
        body =
            "Sua solicitação foi aprovada. Papéis autorizados: "
                + value(values, "roles")
                + ". O link de primeiro acesso expira em 72 horas.";
      }
      case ACCESS_DENIED -> {
        title = "Atualização da solicitação de acesso";
        body =
            "Sua solicitação não foi aprovada. Motivo informado: "
                + value(values, "reason")
                + ". Para esclarecimentos, use o canal institucional do NSS.";
      }
      case BULLETIN_PENDING_REVIEW -> {
        title = "Boletim aguardando revisão";
        body =
            "Há um boletim aguardando revisão. Doença: "
                + value(values, "disease")
                + ". Competência: "
                + value(values, "competence")
                + ". Fingerprint: "
                + value(values, "fingerprint")
                + ".";
      }
      case FILE_RECEIVED -> {
        title = "Arquivo municipal recebido";
        body =
            "O arquivo "
                + value(values, "protocol")
                + " foi recebido para o município "
                + value(values, "municipality")
                + ". Status: "
                + value(values, "status")
                + ".";
      }
      case VET_NOTIFICATION_RECEIPT -> {
        title = "Recibo de notificação veterinária";
        body =
            "A notificação foi recebida. Protocolo: "
                + value(values, "protocol")
                + ". Clínica: "
                + value(values, "clinic")
                + ". Estado: "
                + value(values, "status")
                + ".";
      }
      case VET_NOTIFICATION_REVIEW -> {
        title = "Atualização de notificação veterinária";
        body =
            "Protocolo: "
                + value(values, "protocol")
                + ". Estado: "
                + value(values, "status")
                + ".";
      }
      default -> throw new IllegalStateException("Template não catalogado: " + key);
    }
    String plain =
        title
            + "\n\n"
            + body
            + (actionUrl.equals("#") ? "" : "\n\nAção: " + actionUrl)
            + "\n\nNSS/UENF — Esta mensagem é transacional. Não responda com senhas ou tokens.\n"
            + "Consulte a política de privacidade no portal institucional.";
    String html =
        "<!doctype html><html lang=\"pt-BR\"><body style=\"margin:0;background:#f4f7f8;\">"
            + "<main style=\"max-width:600px;margin:24px auto;padding:24px;background:#fff;font:16px Arial,sans-serif;color:#173042;\">"
            + "<header role=\"banner\"><div role=\"img\" aria-label=\"NSS/UENF\" style=\"font-size:24px;font-weight:700;\">NSS/UENF</div></header>"
            + "<h1 style=\"font-size:22px;\">"
            + escape(title)
            + "</h1><p>"
            + escape(body)
            + "</p>"
            + (actionUrl.equals("#")
                ? ""
                : "<p><a href=\""
                    + escapeAttribute(actionUrl)
                    + "\">Continuar no portal NSS</a></p>")
            + "<footer><p style=\"font-size:13px;\">Mensagem transacional. Nunca envie senhas ou tokens por resposta. "
            + "Consulte a política de privacidade do portal institucional.</p></footer></main></body></html>";
    return new Message(title, plain, html);
  }

  static Message renderVersion(
      String subject, String plainText, String html, Map<String, String> values) {
    return renderVersion(subject, plainText, html, values, Set.of());
  }

  static Message renderVersion(
      String subject,
      String plainText,
      String html,
      Map<String, String> values,
      Set<String> allowedOrigins) {
    if (html.toLowerCase(java.util.Locale.ROOT).contains("<script")
        || html.toLowerCase(java.util.Locale.ROOT).contains("javascript:")
        || html.matches("(?is).*\\bon[a-z]+\\s*=.*")) {
      throw new IllegalArgumentException("template HTML contém conteúdo executável");
    }
    String plain =
        expand(plainText, values, false, allowedOrigins)
            + "\n\nNSS/UENF — Esta mensagem é transacional. Não responda com senhas ou tokens.\n"
            + "Consulte a política de privacidade no portal institucional.";
    return new Message(
        expand(subject, values, false, allowedOrigins),
        plain,
        expand(html, values, true, allowedOrigins));
  }

  private static String value(Map<String, String> values, String key) {
    String value = values == null ? null : values.get(key);
    return value == null || value.isBlank() ? "não informado" : value;
  }

  private static String secureUrl(String value, Set<String> allowedOrigins) {
    if (value == null) return "#";
    try {
      URI uri = URI.create(value);
      String scheme = uri.getScheme();
      String host = uri.getHost();
      if (!"https".equalsIgnoreCase(scheme) || host == null || uri.getUserInfo() != null)
        return "#";
      return allowedOrigins.stream()
              .anyMatch(origin -> origin.equalsIgnoreCase(canonicalOrigin(uri)))
          ? value
          : "#";
    } catch (IllegalArgumentException exception) {
      return "#";
    }
  }

  private static String expand(
      String template, Map<String, String> values, boolean html, Set<String> allowedOrigins) {
    String result = template;
    if (values != null) {
      for (Map.Entry<String, String> entry : values.entrySet()) {
        String value = entry.getValue() == null ? "" : entry.getValue();
        if ("actionUrl".equals(entry.getKey())) value = secureUrl(value, allowedOrigins);
        result = result.replace("{{" + entry.getKey() + "}}", html ? escape(value) : value);
      }
    }
    return result;
  }

  private static String canonicalOrigin(URI uri) {
    int port = uri.getPort();
    return "https://"
        + uri.getHost().toLowerCase(java.util.Locale.ROOT)
        + (port == -1 || port == 443 ? "" : ":" + port);
  }

  private static String escape(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }

  private static String escapeAttribute(String value) {
    return escape(value);
  }
}
