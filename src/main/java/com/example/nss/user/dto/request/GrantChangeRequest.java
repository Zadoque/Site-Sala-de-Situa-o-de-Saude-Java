package com.example.nss.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.util.UUID;

public record GrantChangeRequest(
    @NotBlank String permission, @NotBlank String reason, UUID clinicId) {}
