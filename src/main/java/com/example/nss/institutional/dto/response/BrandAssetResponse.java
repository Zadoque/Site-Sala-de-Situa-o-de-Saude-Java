package com.example.nss.institutional.dto.response;

import java.util.UUID;

public record BrandAssetResponse(
    UUID id, String institutionCode, String originUrl, String rightsReference, int version) {}
