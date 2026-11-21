package com.example.nss.cms.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class CmsAssetGarbageCollectorTest {
  @Test
  void cleanupIsDisabledByDefault() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    var collector = new CmsAssetGarbageCollector(jdbc);

    collector.collect();

    verifyNoInteractions(jdbc);
  }
}
