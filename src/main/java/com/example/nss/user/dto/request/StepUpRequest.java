package com.example.nss.user.dto.request;

import jakarta.validation.constraints.NotBlank;

public record StepUpRequest(@NotBlank String currentPassword) {}
