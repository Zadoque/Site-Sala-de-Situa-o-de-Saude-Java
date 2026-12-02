package com.example.nss.analytics.dto.response;

public record TerritoryItemResponse(
    String code, String name, Long notificationsTotal, String parentDistrictId) {}
