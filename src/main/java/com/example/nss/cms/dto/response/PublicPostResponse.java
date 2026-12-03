package com.example.nss.cms.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record PublicPostResponse(
    @JsonProperty(required = true) UUID id,
    @JsonProperty(required = true) String slug,
    @JsonProperty(required = true) String title,
    @JsonProperty(required = true) String summary,
    @JsonProperty(required = true) String subtitle,
    @JsonProperty(required = true) UUID coverAssetId,
    @JsonProperty(required = true) JsonNode content,
    @JsonProperty(required = true) OffsetDateTime publishedAt) {}
