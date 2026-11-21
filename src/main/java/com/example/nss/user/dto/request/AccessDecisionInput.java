package com.example.nss.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record AccessDecisionInput(@NotBlank String decision, String reason, List<String> targetRoles) {}
