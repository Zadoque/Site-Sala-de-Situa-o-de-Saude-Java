package com.example.nss.institutional.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record TeamMemberRequest(
    @NotBlank @Size(max = 100) String id,
    @NotBlank @Size(max = 160) String displayName,
    @NotBlank @Size(max = 160) String role,
    @Size(max = 2000) String description,
    UUID photoAssetId,
    List<@NotBlank @Size(max = 2048) String> socialLinks,
    @NotNull Boolean visible) {}
