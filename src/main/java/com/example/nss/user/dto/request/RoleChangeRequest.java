package com.example.nss.user.dto.request;

import jakarta.validation.constraints.NotBlank;

public record RoleChangeRequest(
    @NotBlank String role, @NotBlank String reason, @NotBlank String stepUpProof) {}
