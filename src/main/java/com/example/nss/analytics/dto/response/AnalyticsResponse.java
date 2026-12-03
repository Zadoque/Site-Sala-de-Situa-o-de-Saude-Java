package com.example.nss.analytics.dto.response;

import com.example.nss.analytics.entity.Geography;
import java.time.Instant;
import java.util.List;

public record AnalyticsResponse(
    String metric,
    Geography geography,
    FilterResponse filters,
    Long totalNotifications,
    CoverageResponse coverage,
    List<TerritoryItemResponse> items,
    Instant sourceExtractedAt,
    Instant addedAt,
    String publicationFingerprint) {}
