package com.example.nss.cms.repository;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CmsPostRow(
    UUID id,
    String title,
    String slug,
    String summary,
    String subtitle,
    UUID coverAssetId,
    String state,
    OffsetDateTime publishedAt,
    long version,
    UUID revisionId,
    int revisionNumber,
    long authorId,
    String authorName,
    Long reviewerId,
    OffsetDateTime reviewedAt,
    Long publishedById,
    String reason,
    String creditMode,
    String body) {}
