package com.example.nss.cms.dto;

import tools.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PostInput(@NotBlank String title, String summary, @NotNull JsonNode content, String slug) {}
