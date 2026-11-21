package com.example.nss.shared.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class EmailTemplateRendererTest {
  @Test
  void usesOnlyAnActiveVersionWhoseDigestMatches() throws Exception {
    JdbcTemplate jdbc = org.mockito.Mockito.mock(JdbcTemplate.class);
    String subject = "Assunto {{protocol}}";
    String plain = "Protocolo {{protocol}}";
    String html = "<html lang=\"pt-BR\"><body><p>{{protocol}}</p></body></html>";
    String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
        .digest((subject + "\u0000" + plain + "\u0000" + html).getBytes(StandardCharsets.UTF_8)));
    when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), eq("VET_NOTIFICATION_RECEIPT")))
        .thenReturn(List.of(new EmailTemplateRenderer.TemplateRow(subject, plain, html, digest)));
    var renderer = new EmailTemplateRenderer(jdbc);
    var message = renderer.render(EmailTemplateCatalog.Key.VET_NOTIFICATION_RECEIPT, Map.of("protocol", "VET-1"));
    org.junit.jupiter.api.Assertions.assertEquals("Assunto VET-1", message.subject());
    org.junit.jupiter.api.Assertions.assertTrue(message.html().contains("VET-1"));
  }
}
