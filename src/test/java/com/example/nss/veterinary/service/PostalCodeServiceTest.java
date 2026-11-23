package com.example.nss.veterinary.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.nss.user.service.AuthRateLimiter;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class PostalCodeServiceTest {
  @Mock JdbcTemplate jdbc;
  @Mock AuthRateLimiter rateLimiter;
  @Mock ObjectMapper mapper;

  @Test
  void normalizesCepUsesCachedValueAndRegistersRateLimit() {
    Map<String, Object> cached = Map.of("postalCode", "28000000", "street", "Rua Teste", "neighborhood", "Centro", "city", "Campos", "state", "RJ", "source", "TEST");
    when(jdbc.query(anyString(), any(RowMapper.class), eq("28000000"))).thenReturn(List.of(cached));

    var result = new PostalCodeService(jdbc, mapper, rateLimiter).lookup("28.000-000", "agent@nss.test");

    assertEquals(cached, result);
    verify(rateLimiter).registerPostalCodeAttempt("agent@nss.test");
    verify(jdbc).query(anyString(), any(RowMapper.class), eq("28000000"));
  }

  @Test
  void rejectsInvalidCepBeforeCallingProviderOrRateLimiter() {
    assertThrows(IllegalArgumentException.class, () -> new PostalCodeService(jdbc, mapper, rateLimiter).lookup("123", "agent@nss.test"));
    verifyNoInteractions(rateLimiter, jdbc, mapper);
  }
}
