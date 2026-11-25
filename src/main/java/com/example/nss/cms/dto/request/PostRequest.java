package com.example.nss.cms.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

public record PostRequest(
    @NotBlank String title, String summary, @NotNull JsonNode content, String slug) {}
