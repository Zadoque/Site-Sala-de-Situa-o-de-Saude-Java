package com.example.nss.institutional.dto.response;

import java.util.List;

public record BrandResponse(
    String version,
    BrandWordmarkResponse wordmark,
    List<String> institutionalOrder,
    List<BrandAssetResponse> assets) {}
