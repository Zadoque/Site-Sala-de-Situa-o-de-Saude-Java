package com.example.nss.analytics.repository;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.entity.AnalyticsResult;
import com.example.nss.analytics.entity.CoverageStatus;
import com.example.nss.analytics.entity.Geography;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class AnalyticsResponseCacheTest {
  private final StringRedisTemplate redis = org.mockito.Mockito.mock(StringRedisTemplate.class);
  private final ValueOperations<String, String> values =
      org.mockito.Mockito.mock(ValueOperations.class);
  private final AnalyticsResponseCache cache =
      new AnalyticsResponseCache(
          redis, new ObjectMapper().findAndRegisterModules(), Duration.ofMinutes(1), "test");

  @Test
  void storesAndReadsAResponse() {
    AnalyticsResult response = response();
    when(redis.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenReturn(json(response));

    cache.put("municipalities|DENG|2024", response);

    assertEquals(response, cache.get("municipalities|DENG|2024"));
    verify(values).set(anyString(), anyString(), any(Duration.class));
  }

  @Test
  void returnsMissWhenRedisHasNoValue() {
    when(redis.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenReturn(null);

    assertNull(cache.get("missing"));
  }

  @Test
  void failsOpenWhenRedisIsUnavailable() {
    when(redis.opsForValue()).thenReturn(values);
    doThrow(new IllegalStateException("redis down"))
        .when(values)
        .set(anyString(), anyString(), any(Duration.class));

    cache.put("unavailable", response());
    assertNull(cache.get("unavailable"));
  }

  @Test
  void readsEntriesWrittenWithThePreviousResponseModel() {
    AnalyticsResponse legacy =
        new AnalyticsResponse(
            "notifications",
            Geography.MUNICIPALITY,
            new AnalyticsResponse.FilterResponse("DENG", 2024, null, null, null, null, null),
            1L,
            new AnalyticsResponse.Coverage(CoverageStatus.AVAILABLE, 1L, 0L),
            List.of(),
            null,
            null);
    when(redis.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenReturn(json(legacy));

    assertNotNull(cache.get("legacy-key"));
  }

  private AnalyticsResult response() {
    return new AnalyticsResult(
        "notifications",
        Geography.MUNICIPALITY,
        new AnalyticsResult.FilterResponse("DENG", 2024, null, null, null, null, null),
        1L,
        new AnalyticsResult.Coverage(CoverageStatus.AVAILABLE, 1L, 0L),
        List.of(),
        Instant.parse("2026-11-21T12:00:00Z"),
        Instant.parse("2026-11-21T12:05:00Z"));
  }

  private String json(AnalyticsResult value) {
    try {
      return new ObjectMapper().findAndRegisterModules().writeValueAsString(value);
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  private String json(AnalyticsResponse value) {
    try {
      return new ObjectMapper().findAndRegisterModules().writeValueAsString(value);
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }
}
