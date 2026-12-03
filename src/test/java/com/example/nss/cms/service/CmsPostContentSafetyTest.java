package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.nss.cms.dto.request.PostRequest;
import com.example.nss.cms.entity.CreditMode;
import java.util.Set;
import java.util.UUID;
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

  @Test
  void validatesDocumentShapeAndNestedNodeLimits() throws Exception {
    for (String document :
        new String[] {
          "null",
          "[]",
          "{}",
          "{\"schemaVersion\":2,\"type\":\"doc\",\"content\":[]}",
          "{\"schemaVersion\":1,\"type\":\"other\",\"content\":[]}",
          "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":{},\"extra\":true}",
          "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[],\"extra\":true}",
          "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"unknown\":true}]}"
        }) {
      assertThrows(
          IllegalArgumentException.class,
          () -> EditorialContentValidator.validateEditorialContent(mapper.readTree(document)));
    }

    String deep = "{\"type\":\"text\",\"text\":\"x\"}";
    for (int i = 0; i < 33; i++) deep = "{\"type\":\"paragraph\",\"content\":[" + deep + "]}";
    String deepNode = deep;
    assertThrows(
        IllegalArgumentException.class,
        () -> EditorialContentValidator.validateEditorialContent(doc(deepNode)));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            EditorialContentValidator.validateEditorialContent(
                doc(
                    "{\"type\":\"paragraph\",\"content\":[]}"
                        .replace("[]", "[" + "null,".repeat(500) + "null]"))));
    String longText = "{\"type\":\"text\",\"text\":\"" + "x".repeat(600) + "\"}";
    String oversized =
        "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":["
            + String.join(",", java.util.Collections.nCopies(1800, longText))
            + "]}";
    assertThrows(
        IllegalArgumentException.class,
        () -> EditorialContentValidator.validateEditorialContent(mapper.readTree(oversized)));
    String tooManyChildren =
        "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[" + "null,".repeat(2000) + "null]}";
    assertThrows(
        IllegalArgumentException.class,
        () -> EditorialContentValidator.validateEditorialContent(mapper.readTree(tooManyChildren)));
  }

  @Test
  void validatesNodeAttributesMarksAndTextBounds() throws Exception {
    for (String node :
        new String[] {
          "null",
          "{\"type\":\"paragraph\",\"attrs\":[]}",
          "{\"type\":\"paragraph\",\"attrs\":{\"unknown\":true}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"level\":2}}",
          "{\"type\":\"heading\",\"attrs\":{\"level\":0}}",
          "{\"type\":\"heading\",\"attrs\":{\"level\":7}}",
          "{\"type\":\"heading\",\"attrs\":{\"level\":\"x\"}}",
          "{\"type\":\"orderedList\",\"attrs\":{\"start\":0}}",
          "{\"type\":\"orderedList\",\"attrs\":{\"start\":\"x\"}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"colspan\":2}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"href\":\"http://bad.test\"}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"href\":\"relative\"}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"href\":\"https://bad\\\\path\"}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"href\":\"https://bad.test/\u0001\"}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"href\":\"https://bad.test/"
              + "x".repeat(2049)
              + "\"}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"href\":\"https://bad.test/%ZZ\"}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"title\":\"" + "x".repeat(301) + "\"}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"title\":5}}",
          "{\"type\":\"paragraph\",\"attrs\":{\"assetId\":\"bad\"}}",
          "{\"type\":\"text\"}",
          "{\"type\":\"text\",\"text\":\"" + "x".repeat(20_001) + "\"}",
          "{\"type\":\"paragraph\",\"text\":\"not allowed\"}",
          "{\"type\":\"text\",\"text\":\"ok\",\"marks\":{}}",
          "{\"type\":\"text\",\"text\":\"ok\",\"marks\":[{}]}",
          "{\"type\":\"text\",\"text\":\"ok\",\"marks\":[{\"type\":\"bold\",\"attrs\":{}}]}",
          "{\"type\":\"text\",\"text\":\"ok\",\"marks\":[{\"type\":\"link\"}]}",
          "{\"type\":\"text\",\"text\":\"ok\",\"marks\":[{\"type\":\"bold\",\"unknown\":true}]}"
        }) {
      assertThrows(
          IllegalArgumentException.class,
          () -> EditorialContentValidator.validateEditorialContent(doc(node)));
    }
    String manyMarks =
        "{\"type\":\"text\",\"text\":\"x\",\"marks\":["
            + "{\"type\":\"bold\"},".repeat(8)
            + "{\"type\":\"italic\"}]}";
    assertThrows(
        IllegalArgumentException.class,
        () -> EditorialContentValidator.validateEditorialContent(doc(manyMarks)));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            EditorialContentValidator.validateEditorialContent(
                doc(
                    "{\"type\":\"text\",\"text\":\"x\",\"marks\":[{\"type\":\"link\",\"attrs\":[]}] }")));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            EditorialContentValidator.validateEditorialContent(
                doc(
                    "{\"type\":\"text\",\"text\":\"x\",\"marks\":[{\"type\":\"link\",\"attrs\":{\"title\":8}}]}")));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            EditorialContentValidator.validateEditorialContent(
                doc("{\"type\":\"paragraph\",\"content\":[" + "null,".repeat(500) + "null]}")));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            EditorialContentValidator.validateEditorialContent(
                doc("{\"type\":\"paragraph\",\"content\":{}}")));
    for (String node :
        new String[] {
          "{\"type\":\"heading\",\"attrs\":{\"level\":6}}",
          "{\"type\":\"orderedList\",\"attrs\":{\"start\":2}}",
          "{\"type\":\"tableCell\",\"attrs\":{\"colspan\":2,\"rowspan\":2}}"
        }) {
      assertDoesNotThrow(() -> EditorialContentValidator.validateEditorialContent(doc(node)));
    }
  }

  @Test
  void validatesImageMetadataAndRequestCoverReference() throws Exception {
    String id = "00000000-0000-0000-0000-000000000001";
    String image =
        "{\"type\":\"image\",\"attrs\":{\"assetId\":\""
            + id
            + "\",\"label\":\"L\",\"caption\":\"C\",\"alt\":\"A\",\"credit\":\"N\"}}";
    assertEquals(Set.of(UUID.fromString(id)), EditorialContentValidator.imageAssetIds(doc(image)));
    assertEquals(Set.of(), EditorialContentValidator.imageAssetIds(mapper.readTree("\"text\"")));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            EditorialContentValidator.validateContent(
                new PostRequest(
                    "Title", null, null, doc(image), null, UUID.randomUUID(), CreditMode.AUTHOR)));
    assertDoesNotThrow(
        () ->
            EditorialContentValidator.validateContent(
                new PostRequest(
                    "Title",
                    null,
                    null,
                    doc(image),
                    null,
                    UUID.fromString(id),
                    CreditMode.AUTHOR)));
    assertDoesNotThrow(
        () ->
            EditorialContentValidator.validateContent(
                new PostRequest("Title", null, null, doc(image), null, null, CreditMode.AUTHOR)));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            EditorialContentValidator.validateContent(
                new PostRequest("Title", null, null, doc(image), null, null, null)));

    for (String badImage :
        new String[] {
          "{\"type\":\"image\",\"attrs\":{}}",
          "{\"type\":\"image\",\"attrs\":{\"assetId\":\""
              + id
              + "\",\"label\":\" \",\"caption\":\"C\",\"alt\":\"A\",\"credit\":\"N\"}}",
          "{\"type\":\"image\",\"attrs\":{\"assetId\":\""
              + id
              + "\",\"label\":\""
              + "x".repeat(121)
              + "\",\"caption\":\"C\",\"alt\":\"A\",\"credit\":\"N\"}}",
          "{\"type\":\"image\",\"attrs\":{\"assetId\":\""
              + id
              + "\",\"label\":\"L\",\"caption\":\""
              + "x".repeat(601)
              + "\",\"alt\":\"A\",\"credit\":\"N\"}}",
          "{\"type\":\"image\",\"attrs\":{\"assetId\":\""
              + id
              + "\",\"label\":\"L\",\"caption\":\"C\",\"alt\":\""
              + "x".repeat(301)
              + "\",\"credit\":\"N\"}}",
          "{\"type\":\"image\",\"attrs\":{\"assetId\":\""
              + id
              + "\",\"label\":\"L\",\"caption\":\"C\",\"alt\":\"A\",\"credit\":\""
              + "x".repeat(241)
              + "\"}}",
          "{\"type\":\"image\",\"attrs\":{\"assetId\":\""
              + id
              + "\",\"label\":\"L\",\"caption\":\"C\",\"alt\":\"A\",\"credit\":\"N\"},\"content\":[]}"
        }) {
      assertThrows(
          IllegalArgumentException.class,
          () -> EditorialContentValidator.validateEditorialContent(doc(badImage)));
    }
  }

  private tools.jackson.databind.JsonNode doc(String node) {
    try {
      return mapper.readTree("{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[" + node + "]}");
    } catch (Exception e) {
      throw new IllegalArgumentException(e);
    }
  }
}
