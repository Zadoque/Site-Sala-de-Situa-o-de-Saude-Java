package com.example.nss.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record AccessDecisionRequest(
    @NotBlank String decision, String reason, List<String> approvedPermissions) {}
