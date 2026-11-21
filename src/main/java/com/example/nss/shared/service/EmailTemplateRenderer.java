package com.example.nss.shared.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Resolves approved database versions without making an empty/unverified catalog authoritative. */
@Service
@RequiredArgsConstructor
@Slf4j
public class EmailTemplateRenderer {
  private final JdbcTemplate jdbc;

  public EmailTemplateCatalog.Message render(EmailTemplateCatalog.Key key, Map<String, String> values) {
    List<TemplateRow> rows = jdbc.query(
        "SELECT subject_template, plain_text_template, html_template, content_sha256 FROM messaging.email_template_versions WHERE template_key = ? AND status = 'ACTIVE'",
        (rs, row) -> new TemplateRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)), key.name());
    if (rows.isEmpty()) return EmailTemplateCatalog.render(key, values);
    TemplateRow template = rows.getFirst();
    String digest = sha256(template.subject() + "\u0000" + template.plainText() + "\u0000" + template.html());
    if (!digest.equalsIgnoreCase(template.digest())) {
      log.warn("Versão ativa de template {} com digest divergente; usando catálogo compilado", key);
      return EmailTemplateCatalog.render(key, values);
    }
    try {
      return EmailTemplateCatalog.renderVersion(template.subject(), template.plainText(), template.html(), values);
    } catch (IllegalArgumentException exception) {
      log.warn("Versão ativa de template {} rejeitada; usando catálogo compilado", key);
      return EmailTemplateCatalog.render(key, values);
    }
  }

  private String sha256(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponível", exception);
    }
  }

  record TemplateRow(String subject, String plainText, String html, String digest) {}
}
