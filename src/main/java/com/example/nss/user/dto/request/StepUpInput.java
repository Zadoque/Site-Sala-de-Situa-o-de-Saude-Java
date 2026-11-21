package com.example.nss.user.dto.request;

import jakarta.validation.constraints.NotBlank;

public record StepUpInput(@NotBlank String currentPassword) {}
