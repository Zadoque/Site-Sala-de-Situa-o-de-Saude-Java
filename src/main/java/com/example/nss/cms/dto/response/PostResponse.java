package com.example.nss.cms.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record PostResponse(
    UUID id,
    String title,
    String slug,
    String state,
    OffsetDateTime publishedAt,
    long version,
    JsonNode content) {}
