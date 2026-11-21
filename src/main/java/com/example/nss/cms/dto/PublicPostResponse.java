package com.example.nss.cms.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PublicPostResponse(
    UUID id,
    String slug,
    String title,
    String body,
    OffsetDateTime publishedAt) {}
