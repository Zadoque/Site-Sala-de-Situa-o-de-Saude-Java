package com.example.nss.user.dto.request;

import jakarta.validation.constraints.NotBlank;

public record AccessVerificationRequest(@NotBlank String token) {}
