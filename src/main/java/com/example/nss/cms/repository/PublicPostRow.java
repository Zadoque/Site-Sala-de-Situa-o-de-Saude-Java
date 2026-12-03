package com.example.nss.cms.repository;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PublicPostRow(
    UUID id,
    String slug,
    String title,
    String summary,
    String subtitle,
    UUID coverAssetId,
    String body,
    OffsetDateTime publishedAt) {}
