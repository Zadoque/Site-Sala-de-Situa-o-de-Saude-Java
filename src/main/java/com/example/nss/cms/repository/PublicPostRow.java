package com.example.nss.cms.repository;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PublicPostRow(
    UUID id, String slug, String title, String body, OffsetDateTime publishedAt) {}
