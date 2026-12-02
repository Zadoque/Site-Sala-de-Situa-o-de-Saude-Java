package com.example.nss.analytics.dto.response;

import com.example.nss.analytics.entity.CoverageStatus;

public record CoverageResponse(
    CoverageStatus status,
    Long mappedNotificationsTotal,
    Long unmappedNotificationsTotal,
    String territorialLevel,
    String reason) {}
