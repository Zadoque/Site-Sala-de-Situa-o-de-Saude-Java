package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.example.nss.cms.dto.mapper.PublicPostMapper;
import com.example.nss.cms.repository.PublicPostRow;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class PublicPostMapperTest {
  @Test
  void returnsStructuredContentAndNullableEditorialFields() {
    var response =
        new PublicPostMapper(new ObjectMapper())
            .toResponse(
                new PublicPostRow(
                    UUID.randomUUID(),
                    "slug",
                    "title",
                    null,
                    null,
                    null,
                    "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[]}",
                    OffsetDateTime.parse("2026-12-03T12:00:00Z")));

    assertNull(response.summary());
    assertNull(response.subtitle());
    assertNull(response.coverAssetId());
    assertEquals("doc", response.content().path("type").asString());
  }
}
