package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

class CmsAssetReferenceServiceTest {
  @Test
  void cannotAttachAnAssetToAAlreadyPublishedRevision() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(7L);
    when(jdbc.queryForObject(anyString(), any(RowMapper.class), any(Object[].class)))
        .thenReturn(new CmsAssetReferenceService.Revision(7L, "PUBLISHED"));

    assertThrows(ResponseStatusException.class, () -> new CmsAssetReferenceService(jdbc)
        .attach(UUID.randomUUID(), UUID.randomUUID(), "alt", null, null, "writer@example.com", false));
  }
}
