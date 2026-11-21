package com.example.nss.shared.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class EmailTemplateCatalogTest {
  @Test
  void rendersAllNormativeKeysWithPlainTextAndAccessibleHtml() {
    for (EmailTemplateCatalog.Key key : EmailTemplateCatalog.Key.values()) {
      var message = EmailTemplateCatalog.render(key, Map.ofEntries(
          Map.entry("actionUrl", "https://nss.example.test/action"),
          Map.entry("organization", "Clínica <NSS>"),
          Map.entry("invitationType", "representante"),
          Map.entry("protocol", "NSS-123"),
          Map.entry("status", "PENDING"),
          Map.entry("roles", "USUARIO_COMUM"),
          Map.entry("reason", "análise"),
          Map.entry("disease", "DENG"),
          Map.entry("competence", "2026-11"),
          Map.entry("fingerprint", "abc123"),
          Map.entry("municipality", "Campos"),
          Map.entry("clinic", "Clínica NSS")));
      assertFalse(message.subject().isBlank());
      assertTrue(message.plainText().contains("NSS/UENF"));
      assertTrue(message.html().contains("lang=\"pt-BR\""));
      assertTrue(message.html().contains("aria-label=\"NSS/UENF\""));
    }
  }

  @Test
  void escapesHtmlAndRejectsNonHttpsActionUrls() {
    var message = EmailTemplateCatalog.render(EmailTemplateCatalog.Key.VET_NOTIFICATION_RECEIPT, Map.of(
        "actionUrl", "javascript:alert(1)",
        "protocol", "<script>",
        "clinic", "Clínica & NSS",
        "status", "RECEIVED"));
    assertFalse(message.html().contains("javascript:"));
    assertTrue(message.html().contains("&lt;script&gt;"));
    assertTrue(message.html().contains("Clínica &amp; NSS"));
    assertFalse(message.html().contains("<script>"));
  }

  @Test
  void veterinaryReceiptContainsNoClinicalIdentityFields() {
    var message = EmailTemplateCatalog.render(EmailTemplateCatalog.Key.VET_NOTIFICATION_RECEIPT, Map.of(
        "protocol", "NSS-VET-1", "clinic", "Clínica NSS", "status", "RECEIVED"));
    assertFalse(message.plainText().contains("tutor"));
    assertFalse(message.plainText().contains("animal"));
    assertFalse(message.html().contains("tutor"));
    assertFalse(message.html().contains("animal"));
  }
}
