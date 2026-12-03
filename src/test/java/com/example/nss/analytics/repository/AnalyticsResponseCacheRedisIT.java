package com.example.nss.analytics.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.dto.response.CoverageResponse;
import com.example.nss.analytics.dto.response.FilterResponse;
import com.example.nss.analytics.entity.CoverageStatus;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.shared.config.DedicatedRedis;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named = "NSS_RUN_REAL_REDIS_TESTS", matches = "true")
class AnalyticsResponseCacheRedisIT {
  @Test
  void roundTripsResponseAndAppliesTtlOnRealRedis() throws Exception {
    var base =
        java.net.URI.create(
            System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379"));
    String redisUrl = base.resolve("/14").toString();
    String revision = "real-it-" + UUID.randomUUID();
    String requestKey = "municipalities|DENG|2026|" + UUID.randomUUID();
    String redisKey = key(revision, requestKey);
    AnalyticsResponse expected = response();

    try (var connection = new DedicatedRedis(redisUrl, Duration.ofSeconds(3))) {
      var cache =
          new AnalyticsResponseCache(
              connection.template(),
              new ObjectMapper().findAndRegisterModules(),
              Duration.ofMinutes(1),
              revision);
      try {
        cache.put(requestKey, expected);
        assertEquals(expected, cache.get(requestKey));
        assertTrue(connection.template().getExpire(redisKey) > 0);
      } finally {
        connection.template().delete(redisKey);
      }
    }
  }

  private AnalyticsResponse response() {
    return new AnalyticsResponse(
        "notifications",
        Geography.MUNICIPALITY,
        new FilterResponse("DENG", 2026, null, null, null, null, null),
        1L,
        new CoverageResponse(CoverageStatus.AVAILABLE, 1L, 0L, null, null),
        List.of(),
        Instant.parse("2026-11-22T12:00:00Z"),
        Instant.parse("2026-11-22T12:05:00Z"),
        "fingerprint");
  }

  private String key(String revision, String requestKey) throws Exception {
    byte[] digest =
        MessageDigest.getInstance("SHA-256")
            .digest((revision + ":" + requestKey).getBytes(StandardCharsets.UTF_8));
    return "nss:analytics:v3:" + HexFormat.of().formatHex(digest);
  }
}
