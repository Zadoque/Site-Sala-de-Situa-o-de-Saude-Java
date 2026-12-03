package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.nss.cms.dto.mapper.PostMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class PostMapperTest {
  @Test
  void assemblesPageMetadataFromCount() {
    var page = new PostMapper(new ObjectMapper()).toPage(List.of(), 1, 20, 41);
    assertEquals(3, page.totalPages());
    assertTrue(page.hasNext());
  }
}
