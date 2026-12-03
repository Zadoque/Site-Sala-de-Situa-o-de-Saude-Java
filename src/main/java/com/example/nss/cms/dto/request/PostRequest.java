package com.example.nss.cms.dto.request;

import com.example.nss.cms.entity.CreditMode;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record PostRequest(
    @NotBlank @Size(min = 3, max = 200) @JsonProperty(required = true) String title,
    @Size(max = 500) String summary,
    @Size(max = 300) String subtitle,
    @NotNull @JsonProperty(required = true) JsonNode content,
    @Size(max = 150) String slug,
    UUID coverAssetId,
    @NotNull @JsonProperty(required = true) CreditMode creditMode) {}
