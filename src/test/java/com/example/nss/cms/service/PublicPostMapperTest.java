package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.nss.cms.dto.mapper.PublicPostMapper;
import com.example.nss.cms.repository.PublicPostRow;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import tools.jackson.databind.ObjectMapper;

class PublicPostMapperTest {
  private final PublicPostMapper mapper = Mappers.getMapper(PublicPostMapper.class);

  @BeforeEach
  void configureMapper() {
    mapper.setObjectMapper(new ObjectMapper());
  }

  @Test
  void returnsStructuredContentAndNullableEditorialFields() {
    var row = row("{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[]}");
    var response = mapper.toResponse(row);

    assertEquals(row.id(), response.id());
    assertEquals(row.slug(), response.slug());
    assertEquals(row.title(), response.title());
    assertEquals(row.publishedAt(), response.publishedAt());
    assertNull(response.summary());
    assertNull(response.subtitle());
    assertNull(response.coverAssetId());
    assertEquals("doc", response.content().path("type").asString());
  }

  @Test
  void rejectsInvalidEditorialContent() {
    assertEquals(
        "conteúdo editorial inválido no banco",
        assertThrows(IllegalStateException.class, () -> mapper.toResponse(row("{"))).getMessage());
    assertThrows(IllegalStateException.class, () -> mapper.toResponse(null));
  }

  private PublicPostRow row(String body) {
    return new PublicPostRow(
        UUID.randomUUID(),
        "slug",
        "title",
        null,
        null,
        null,
        body,
        OffsetDateTime.parse("2026-12-03T12:00:00Z"));
  }
}
