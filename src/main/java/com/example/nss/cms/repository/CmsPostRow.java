package com.example.nss.cms.repository;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CmsPostRow(
    UUID id,
    String title,
    String slug,
    String state,
    OffsetDateTime publishedAt,
    long version,
    String body) {}
