package com.example.nss.shared.repository;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EmailTemplateRepository {
  private final JdbcTemplate jdbc;

  public EmailTemplateRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<TemplateRow> findActive(String key) {
    return jdbc.query(
        "SELECT subject_template, plain_text_template, html_template, content_sha256 FROM messaging.email_template_versions WHERE template_key = ? AND status = 'ACTIVE'",
        (rs, row) ->
            new TemplateRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)),
        key);
  }

  public record TemplateRow(String subject, String plainText, String html, String digest) {}
}
