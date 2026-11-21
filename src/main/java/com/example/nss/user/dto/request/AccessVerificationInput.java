package com.example.nss.user.dto.request;

import jakarta.validation.constraints.NotBlank;

public record AccessVerificationInput(@NotBlank String token) {}
