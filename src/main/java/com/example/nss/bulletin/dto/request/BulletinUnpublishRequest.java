package com.example.nss.bulletin.dto.request;

import jakarta.validation.constraints.NotBlank;

public record BulletinUnpublishRequest(long version, @NotBlank String reason) {}
