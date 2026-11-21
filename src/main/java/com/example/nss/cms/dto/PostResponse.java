package com.example.nss.cms.dto;

import tools.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PostResponse(UUID id, String title, String slug, String state, OffsetDateTime publishedAt,
    long version, JsonNode content) {}
