package com.example.nss.cms.dto.response;

import java.util.UUID;

public record AssetResponse(
    UUID id, String sha256, String mimeType, long sizeBytes, int widthPx, int heightPx) {}
