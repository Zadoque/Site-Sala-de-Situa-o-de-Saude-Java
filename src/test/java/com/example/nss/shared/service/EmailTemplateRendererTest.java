package com.example.nss.shared.service;

import static org.mockito.Mockito.when;

import com.example.nss.shared.repository.EmailTemplateRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EmailTemplateRendererTest {
  @Test
  void restrictsActionsToConfiguredPortalOrigins() {
    EmailTemplateRepository repository = org.mockito.Mockito.mock(EmailTemplateRepository.class);
    when(repository.findActive("VERIFY_EMAIL")).thenReturn(List.of());
    var renderer = new EmailTemplateRenderer(repository);
    org.springframework.test.util.ReflectionTestUtils.setField(
        renderer, "frontendUrl", "https://localhost:8443");
    org.springframework.test.util.ReflectionTestUtils.setField(
        renderer, "firstAccessFrontendUrl", "https://localhost:8443");

    var accepted =
        renderer.render(
            EmailTemplateCatalog.Key.VERIFY_EMAIL,
            Map.of("actionUrl", "https://localhost:8443/confirmar-acesso?token=x"));
    var rejected =
        renderer.render(
            EmailTemplateCatalog.Key.VERIFY_EMAIL,
            Map.of("actionUrl", "https://attacker.example/confirmar-acesso?token=x"));

    org.junit.jupiter.api.Assertions.assertTrue(
        accepted.html().contains("href=\"https://localhost:8443/confirmar-acesso?token=x\""));
    org.junit.jupiter.api.Assertions.assertFalse(
        rejected.html().contains("href=\"https://attacker.example"));
  }

  @Test
  void usesOnlyAnActiveVersionWhoseDigestMatches() throws Exception {
    EmailTemplateRepository repository = org.mockito.Mockito.mock(EmailTemplateRepository.class);
    String subject = "Assunto {{protocol}}";
    String plain = "Protocolo {{protocol}}";
    String html = "<html lang=\"pt-BR\"><body><p>{{protocol}}</p></body></html>";
    String digest =
        HexFormat.of()
            .formatHex(
                MessageDigest.getInstance("SHA-256")
                    .digest(
                        (subject + "\u0000" + plain + "\u0000" + html)
                            .getBytes(StandardCharsets.UTF_8)));
    when(repository.findActive("VET_NOTIFICATION_RECEIPT"))
        .thenReturn(List.of(new EmailTemplateRepository.TemplateRow(subject, plain, html, digest)));
    var renderer = new EmailTemplateRenderer(repository);
    var message =
        renderer.render(
            EmailTemplateCatalog.Key.VET_NOTIFICATION_RECEIPT, Map.of("protocol", "VET-1"));
    org.junit.jupiter.api.Assertions.assertEquals("Assunto VET-1", message.subject());
    org.junit.jupiter.api.Assertions.assertTrue(message.html().contains("VET-1"));
  }

  @Test
  void fallsBackWhenActiveActionTemplateOmitsLinkInEitherBody() throws Exception {
    EmailTemplateRepository repository = org.mockito.Mockito.mock(EmailTemplateRepository.class);
    String subject = "Convite";
    String plain = "Convite para {{organization}}";
    String html = "<html lang=\"pt-BR\"><body>Convite</body></html>";
    String digest =
        HexFormat.of()
            .formatHex(
                MessageDigest.getInstance("SHA-256")
                    .digest(
                        (subject + "\u0000" + plain + "\u0000" + html)
                            .getBytes(StandardCharsets.UTF_8)));
    when(repository.findActive("INVITATION"))
        .thenReturn(List.of(new EmailTemplateRepository.TemplateRow(subject, plain, html, digest)));
    var renderer = new EmailTemplateRenderer(repository);
    org.springframework.test.util.ReflectionTestUtils.setField(
        renderer, "frontendUrl", "https://localhost:8443");
    org.springframework.test.util.ReflectionTestUtils.setField(
        renderer, "firstAccessFrontendUrl", "https://localhost:8443");

    var message =
        renderer.render(
            EmailTemplateCatalog.Key.INVITATION,
            Map.of(
                "organization",
                "o portal NSS",
                "invitationType",
                "primeiro acesso",
                "actionUrl",
                "https://localhost:8443/primeiro-acesso?token=secret"));

    org.junit.jupiter.api.Assertions.assertTrue(
        message.plainText().contains("https://localhost:8443/primeiro-acesso?token=secret"));
    org.junit.jupiter.api.Assertions.assertTrue(
        message.html().contains("href=\"https://localhost:8443/primeiro-acesso?token=secret\""));
  }
}
