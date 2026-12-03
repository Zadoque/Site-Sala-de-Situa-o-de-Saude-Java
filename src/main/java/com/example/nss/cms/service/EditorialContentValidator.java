package com.example.nss.cms.service;

import com.example.nss.cms.dto.request.PostRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

final class EditorialContentValidator {
  private static final Pattern UNSAFE_MARKUP =
      Pattern.compile(
          "(?is)<\\s*/?\\s*(script|iframe|object|embed|style|link|meta)\\b|on[a-z]+\\s*=|\\bjavascript\\s*:|\\bdata\\s*:\\s*text/html");

  static void validateContent(PostRequest input) {
    validateEditorialContent(input.content());
    if (input.creditMode() == null) invalidDocument();
    if (input.coverAssetId() != null
        && !imageAssetIds(input.content()).contains(input.coverAssetId()))
      throw new IllegalArgumentException("a capa deve corresponder a uma imagem do documento");
  }

  static void validateEditorialContent(JsonNode content) {
    if (content == null
        || !content.isObject()
        || !content.path("schemaVersion").isIntegralNumber()
        || content.path("schemaVersion").asInt(-1) != 1
        || !"doc".equals(content.path("type").asText())
        || !content.path("content").isArray()
        || content.path("content").size() > 2000
        || containsUnsafeMarkup(content)) {
      throw new IllegalArgumentException("conteúdo editorial inválido");
    }
    content
        .properties()
        .forEach(
            entry -> {
              if (!Set.of("schemaVersion", "type", "content").contains(entry.getKey()))
                invalidDocument();
            });
    if (content.toString().getBytes(StandardCharsets.UTF_8).length > 1_048_576)
      throw new IllegalArgumentException("documento editorial excede 1 MiB");
    int[] images = {0};
    for (JsonNode child : content.path("content")) validateNode(child, 1, images);
    if (images[0] > 10) throw new IllegalArgumentException("máximo de 10 ocorrências de imagem");
  }

  private static final Set<String> NODE_TYPES =
      Set.of(
          "doc",
          "paragraph",
          "heading",
          "blockquote",
          "codeBlock",
          "bulletList",
          "orderedList",
          "listItem",
          "table",
          "tableRow",
          "tableHeader",
          "tableCell",
          "horizontalRule",
          "text",
          "hardBreak",
          "image");
  private static final Set<String> ATTRS =
      Set.of(
          "level",
          "start",
          "href",
          "title",
          "assetId",
          "label",
          "caption",
          "alt",
          "credit",
          "colspan",
          "rowspan",
          "colwidth");
  private static final Set<String> MARK_TYPES =
      Set.of("bold", "italic", "underline", "strike", "subscript", "superscript", "link");

  private static void validateNode(JsonNode node, int depth, int... images) {
    if (depth > 32
        || !node.isObject()
        || !node.path("type").isTextual()
        || !NODE_TYPES.contains(node.path("type").asText())) invalidDocument();
    node.properties()
        .forEach(
            entry -> {
              if (!Set.of("type", "text", "attrs", "marks", "content").contains(entry.getKey()))
                invalidDocument();
            });
    String type = node.path("type").asText();
    JsonNode attrs = node.path("attrs");
    if (!attrs.isMissingNode()) {
      if (!attrs.isObject()) invalidDocument();
      attrs
          .properties()
          .forEach(
              entry -> {
                if (!ATTRS.contains(entry.getKey())) invalidDocument();
              });
      if (attrs.has("level")
          && (!"heading".equals(type)
              || !attrs.path("level").canConvertToInt()
              || attrs.path("level").asInt() < 1
              || attrs.path("level").asInt() > 6)) invalidDocument();
      if (attrs.has("start")
          && (!"orderedList".equals(type)
              || !attrs.path("start").canConvertToInt()
              || attrs.path("start").asInt() < 1)) invalidDocument();
      if ((attrs.has("colspan") || attrs.has("rowspan") || attrs.has("colwidth"))
          && !Set.of("tableCell", "tableHeader").contains(type)) invalidDocument();
      if (attrs.has("href")
          && (!attrs.path("href").isTextual() || !safeHref(attrs.path("href").asText())))
        invalidDocument();
      if (attrs.has("title")
          && (!attrs.path("title").isTextual() || attrs.path("title").asText().length() > 300))
        invalidDocument();
      if (attrs.has("assetId")) {
        try {
          UUID.fromString(attrs.path("assetId").asText());
        } catch (RuntimeException e) {
          invalidDocument();
        }
      }
    }
    if ("text".equals(type)) {
      if (!node.path("text").isTextual() || node.path("text").asText().length() > 20_000)
        invalidDocument();
      if (containsUnsafeMarkup(node.path("text"))) invalidDocument();
    } else if (node.has("text")) invalidDocument();
    if ("image".equals(type)) {
      images[0]++;
      for (String required : Set.of("assetId", "label", "caption", "alt", "credit"))
        if (!attrs.path(required).isTextual() || attrs.path(required).asText().isBlank())
          invalidDocument();
      if (attrs.path("label").asText().length() > 120
          || attrs.path("caption").asText().length() > 600
          || attrs.path("alt").asText().length() > 300
          || attrs.path("credit").asText().length() > 240) invalidDocument();
      if (node.has("content") || node.has("marks")) invalidDocument();
    }
    JsonNode marks = node.path("marks");
    if (!marks.isMissingNode()) {
      if (!marks.isArray() || marks.size() > 8) invalidDocument();
      for (JsonNode mark : marks) {
        if (!mark.isObject()
            || !mark.path("type").isTextual()
            || !MARK_TYPES.contains(mark.path("type").asText())) invalidDocument();
        mark.properties()
            .forEach(
                entry -> {
                  if (!Set.of("type", "attrs").contains(entry.getKey())) invalidDocument();
                });
        JsonNode markAttrs = mark.path("attrs");
        if (mark.has("attrs") && !"link".equals(mark.path("type").asText())) invalidDocument();
        if (!markAttrs.isMissingNode()) {
          if (!markAttrs.isObject()) invalidDocument();
          markAttrs
              .properties()
              .forEach(
                  entry -> {
                    if (!Set.of("href", "title").contains(entry.getKey())) invalidDocument();
                  });
          if (markAttrs.has("href")
              && (!markAttrs.path("href").isTextual()
                  || !safeHref(markAttrs.path("href").asText()))) invalidDocument();
          if (markAttrs.has("title")
              && (!markAttrs.path("title").isTextual()
                  || markAttrs.path("title").asText().length() > 300)) invalidDocument();
        }
        if ("link".equals(mark.path("type").asText()) && !markAttrs.has("href")) invalidDocument();
      }
    }
    JsonNode children = node.path("content");
    if (!children.isMissingNode()) {
      if (!children.isArray() || children.size() > 500) invalidDocument();
      for (JsonNode child : children) validateNode(child, depth + 1, images);
    }
  }

  private static boolean safeHref(String value) {
    if (value.length() > 2048
        || value.startsWith("//")
        || value.contains("\\")
        || value.chars().anyMatch(Character::isISOControl)) return false;
    try {
      URI uri = URI.create(value.trim());
      String scheme = uri.getScheme();
      return scheme == null
          ? value.startsWith("/") && !value.startsWith("//")
          : "https".equalsIgnoreCase(scheme);
    } catch (RuntimeException e) {
      return false;
    }
  }

  static Set<UUID> imageAssetIds(JsonNode document) {
    Set<UUID> ids = new java.util.HashSet<>();
    collectImageAssetIds(document, ids);
    return ids;
  }

  private static void collectImageAssetIds(JsonNode node, Set<UUID> ids) {
    if ("image".equals(node.path("type").asText())
        && node.path("attrs").path("assetId").isTextual())
      ids.add(UUID.fromString(node.path("attrs").path("assetId").asText()));
    if (node.isContainer()) for (JsonNode child : node) collectImageAssetIds(child, ids);
  }

  private static void invalidDocument() {
    throw new IllegalArgumentException("documento editorial inválido");
  }

  private static boolean containsUnsafeMarkup(JsonNode node) {
    if (node.isTextual()) return UNSAFE_MARKUP.matcher(node.textValue()).find();
    if (node.isContainer()) {
      for (JsonNode child : node) if (containsUnsafeMarkup(child)) return true;
    }
    return false;
  }
}
