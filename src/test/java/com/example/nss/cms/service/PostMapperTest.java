package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.nss.cms.dto.mapper.PostMapper;
import com.example.nss.cms.entity.CreditMode;
import com.example.nss.cms.repository.CmsPostRow;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import tools.jackson.databind.ObjectMapper;

class PostMapperTest {
  private final PostMapper mapper = Mappers.getMapper(PostMapper.class);

  @BeforeEach
  void configureMapper() {
    mapper.setObjectMapper(new ObjectMapper());
  }

  @Test
  void assemblesPageMetadataFromCount() {
    var page = mapper.toPage(List.of(), 1, 20, 41);
    assertEquals(3, page.totalPages());
    assertTrue(page.hasNext());
  }

  @Test
  void mapsEditorialProjectionAndParsesContent() {
    var row = row("AUTHOR", "{\"type\":\"doc\"}");
    var response = mapper.toResponse(row);
    assertEquals(row.id(), response.id());
    assertEquals(row.title(), response.title());
    assertEquals(row.revisionId(), response.revisionId());
    assertEquals(row.version(), response.version());
    assertEquals(row.authorName(), response.authorName());
    assertEquals(CreditMode.AUTHOR, response.creditMode());
    assertEquals("doc", response.content().path("type").asString());
    assertNull(response.reviewerId());
  }

  @Test
  void rejectsInvalidEditorialContentAndCreditMode() {
    assertEquals(
        "conteúdo editorial inválido no banco",
        assertThrows(IllegalStateException.class, () -> mapper.toResponse(row("AUTHOR", "{")))
            .getMessage());
    assertThrows(IllegalStateException.class, () -> mapper.toResponse(row("INVALID", "{}")));
    assertThrows(IllegalStateException.class, () -> mapper.toResponse(null));
  }

  private CmsPostRow row(String creditMode, String body) {
    return new CmsPostRow(
        UUID.randomUUID(),
        "Title",
        "slug",
        null,
        null,
        null,
        "DRAFT",
        null,
        2L,
        UUID.randomUUID(),
        1,
        7L,
        "Author",
        null,
        null,
        null,
        null,
        creditMode,
        body);
  }
}
