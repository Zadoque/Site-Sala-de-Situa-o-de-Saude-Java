package com.example.nss.bulletin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record BulletinUnpublishRequest(@NotNull Long version, @NotBlank String reason) {}
