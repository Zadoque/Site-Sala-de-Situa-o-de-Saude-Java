package com.example.nss.cms.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PostUnpublishRequest(@NotNull Long version, @NotBlank String reason) {}
