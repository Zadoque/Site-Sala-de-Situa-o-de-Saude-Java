package com.example.nss.shared.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Resolves approved database versions without making an empty/unverified catalog authoritative. */
@Service
@RequiredArgsConstructor
@Slf4j
public class EmailTemplateRenderer {
  private final JdbcTemplate jdbc;
  @Value("${api.frontend-url:https://nss.example.test}") private String frontendUrl = "https://nss.example.test";
  @Value("${api.first-access.frontend-url:http://localhost:5173}") private String firstAccessFrontendUrl = "http://localhost:5173";

  public EmailTemplateCatalog.Message render(EmailTemplateCatalog.Key key, Map<String, String> values) {
    List<TemplateRow> rows = jdbc.query(
        "SELECT subject_template, plain_text_template, html_template, content_sha256 FROM messaging.email_template_versions WHERE template_key = ? AND status = 'ACTIVE'",
        (rs, row) -> new TemplateRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)), key.name());
    Set<String> allowedOrigins = Set.copyOf(java.util.List.of(origin(frontendUrl), origin(firstAccessFrontendUrl)));
    if (rows.isEmpty()) return EmailTemplateCatalog.render(key, values, allowedOrigins);
    TemplateRow template = rows.getFirst();
    String digest = sha256(template.subject() + "\u0000" + template.plainText() + "\u0000" + template.html());
    if (!digest.equalsIgnoreCase(template.digest())) {
      log.warn("Versão ativa de template {} com digest divergente; usando catálogo compilado", key);
      return EmailTemplateCatalog.render(key, values, allowedOrigins);
    }
    if (values != null && values.containsKey("actionUrl") && values.get("actionUrl") != null
        && !values.get("actionUrl").isBlank()
        && (!template.plainText().contains("{{actionUrl}}") || !template.html().contains("{{actionUrl}}"))) {
      log.warn("Versão ativa de template {} sem actionUrl em texto e HTML; usando catálogo compilado", key);
      return EmailTemplateCatalog.render(key, values, allowedOrigins);
    }
    try {
      return EmailTemplateCatalog.renderVersion(template.subject(), template.plainText(), template.html(), values, allowedOrigins);
    } catch (IllegalArgumentException exception) {
      log.warn("Versão ativa de template {} rejeitada; usando catálogo compilado", key);
      return EmailTemplateCatalog.render(key, values, allowedOrigins);
    }
  }

  private String sha256(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponível", exception);
    }
  }

  private String origin(String value) {
    try {
      java.net.URI uri = java.net.URI.create(value);
      if (uri.getScheme() == null || uri.getHost() == null) return "";
      int port = uri.getPort();
      return uri.getScheme().toLowerCase(java.util.Locale.ROOT) + "://"
          + uri.getHost().toLowerCase(java.util.Locale.ROOT)
          + (port == -1 || ("https".equalsIgnoreCase(uri.getScheme()) && port == 443)
              || ("http".equalsIgnoreCase(uri.getScheme()) && port == 80) ? "" : ":" + port);
    } catch (IllegalArgumentException exception) { return ""; }
  }

  record TemplateRow(String subject, String plainText, String html, String digest) {}
}
