package com.example.nss.analytics.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.dto.response.CoverageResponse;
import com.example.nss.analytics.dto.response.FilterResponse;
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
    AnalyticsResponse response = response();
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
  void usesVersionedNamespaceToInvalidateResponsesFromPreviousFilterSemantics() {
    when(redis.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenReturn(null);

    assertNull(cache.get("territorial-filter"));

    verify(values)
        .get(
            org.mockito.ArgumentMatchers.argThat(
                (String key) -> key.startsWith("nss:analytics:v3:")));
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
  void readsJsonWrittenWithTheRemovedInternalResultModel() {
    String legacy =
        "{\"metric\":\"notifications\",\"geography\":\"MUNICIPALITY\","
            + "\"filters\":{\"disease\":\"DENG\",\"year\":2024,\"month\":null,"
            + "\"sex\":null,\"ageBand\":null,\"municipalityCode\":null,"
            + "\"districtCode\":null,\"ufCode\":null,\"regionCode\":null},"
            + "\"totalNotifications\":1,\"coverage\":{\"status\":\"AVAILABLE\","
            + "\"mappedNotificationsTotal\":1,\"unmappedNotificationsTotal\":0,"
            + "\"territorialLevel\":null,\"reason\":null},\"items\":[],"
            + "\"sourceExtractedAt\":null,\"addedAt\":null}";
    when(redis.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenReturn(legacy);

    var response = cache.get("legacy-key");
    assertNotNull(response);
    assertEquals("DENG", response.filters().disease());
    assertEquals(1L, response.totalNotifications());
  }

  private AnalyticsResponse response() {
    return new AnalyticsResponse(
        "notifications",
        Geography.MUNICIPALITY,
        new FilterResponse("DENG", 2024, null, null, null, null, null),
        1L,
        new CoverageResponse(CoverageStatus.AVAILABLE, 1L, 0L, null, null),
        List.of(),
        Instant.parse("2026-11-21T12:00:00Z"),
        Instant.parse("2026-11-21T12:05:00Z"),
        "fingerprint");
  }

  private String json(AnalyticsResponse value) {
    try {
      return new ObjectMapper().findAndRegisterModules().writeValueAsString(value);
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }
}
