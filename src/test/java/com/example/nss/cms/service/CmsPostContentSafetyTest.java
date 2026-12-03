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
          IllegalArgumentException.class,
          () -> EditorialContentValidator.validateEditorialContent(content));
    }
  }

  @Test
  void acceptsNormalEditorialText() throws Exception {
    var content =
        mapper.readTree(
            "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"Conteúdo público\"}]}]}");
    assertDoesNotThrow(() -> EditorialContentValidator.validateEditorialContent(content));
  }

  @Test
  void rejectsUnknownNodesAttributesMarksAndUnsafeLinks() throws Exception {
    for (String document :
        new String[] {
          "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"script\"}]}",
          "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"attrs\":{\"onload\":\"x\"}}]}",
          "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"text\",\"text\":\"x\",\"marks\":[{\"type\":\"link\",\"attrs\":{\"href\":\"javascript:alert(1)\"}}]}]}"
        }) {
      assertThrows(
          IllegalArgumentException.class,
          () -> EditorialContentValidator.validateEditorialContent(mapper.readTree(document)));
    }
  }

  @Test
  void permitsHttpsAndInternalLinksButRejectsHttpAndMailto() throws Exception {
    for (String href :
        new String[] {"http://example.test", "mailto:editor@example.test", "//example.test"}) {
      var document =
          mapper.readTree(
              "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"text\",\"text\":\"link\",\"marks\":[{\"type\":\"link\",\"attrs\":{\"href\":\""
                  + href
                  + "\"}}]}]}");
      assertThrows(
          IllegalArgumentException.class,
          () -> EditorialContentValidator.validateEditorialContent(document));
    }
    for (String href : new String[] {"https://example.test/path", "/sobre"}) {
      var document =
          mapper.readTree(
              "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"text\",\"text\":\"link\",\"marks\":[{\"type\":\"link\",\"attrs\":{\"href\":\""
                  + href
                  + "\"}}]}]}");
      assertDoesNotThrow(() -> EditorialContentValidator.validateEditorialContent(document));
    }
  }

  @Test
  void countsRepeatedImageOccurrencesAndRequiresAccessibleMetadata() throws Exception {
    String image =
        "{\"type\":\"image\",\"attrs\":{\"assetId\":\"00000000-0000-0000-0000-000000000001\",\"label\":\"Imagem\",\"caption\":\"Legenda\",\"alt\":\"Descrição\",\"credit\":\"NSS\"}}";
    String document =
        "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":["
            + String.join(",", java.util.Collections.nCopies(11, image))
            + "]}";
    assertThrows(
        IllegalArgumentException.class,
        () -> EditorialContentValidator.validateEditorialContent(mapper.readTree(document)));
    assertDoesNotThrow(
        () ->
            EditorialContentValidator.validateEditorialContent(
                mapper.readTree(
                    "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[" + image + "]}")));
  }
}
