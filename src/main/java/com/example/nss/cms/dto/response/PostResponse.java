package com.example.nss.cms.dto.response;

import com.example.nss.cms.entity.CreditMode;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record PostResponse(
    @JsonProperty(required = true) UUID id,
    @JsonProperty(required = true) String title,
    @JsonProperty(required = true) String slug,
    String summary,
    String subtitle,
    UUID coverAssetId,
    @JsonProperty(required = true) String state,
    OffsetDateTime publishedAt,
    long version,
    @JsonProperty(required = true) UUID revisionId,
    @JsonProperty(required = true) int revisionNumber,
    @JsonProperty(required = true) long authorId,
    @JsonProperty(required = true) String authorName,
    Long reviewerId,
    OffsetDateTime reviewedAt,
    Long publishedById,
    String reason,
    @JsonProperty(required = true) CreditMode creditMode,
    @JsonProperty(required = true) JsonNode content) {}
