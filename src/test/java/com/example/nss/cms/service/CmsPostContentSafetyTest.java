package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class CmsPostContentSafetyTest {
  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  void rejectsUnsafeMarkupVariantsInsideTiptapText() throws Exception {
    for (String value :
        new String[] {
          "<ScRiPt>alert(1)</ScRiPt>",
          "<img onerror=alert(1)>",
          "javascript:alert(1)",
          "data:text/html;base64,abc"
        }) {
      var content =
          mapper.readTree(
              "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":"
                  + mapper.writeValueAsString(value)
                  + "}]}]}");
      assertThrows(
          IllegalArgumentException.class, () -> CmsPostService.validateEditorialContent(content));
    }
  }

  @Test
  void acceptsNormalEditorialText() throws Exception {
    var content =
        mapper.readTree(
            "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"Conteúdo público\"}]}]}");
    assertDoesNotThrow(() -> CmsPostService.validateEditorialContent(content));
  }
}
