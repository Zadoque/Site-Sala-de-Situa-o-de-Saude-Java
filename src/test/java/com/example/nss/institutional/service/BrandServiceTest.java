package com.example.nss.institutional.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class BrandServiceTest {
  @Test
  void usesTypographicFallbackWhenNoApprovedAssetExists() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of());

    var brand = new BrandService(jdbc).published();

    assertEquals("1.1", brand.get("version"));
    assertEquals("TYPOGRAPHIC_FALLBACK", ((java.util.Map<?, ?>) brand.get("wordmark")).get("mode"));
    assertEquals(List.of(), brand.get("assets"));
  }
}
