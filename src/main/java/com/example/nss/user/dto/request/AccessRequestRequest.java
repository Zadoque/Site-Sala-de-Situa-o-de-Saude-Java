package com.example.nss.user.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccessRequestRequest(
    @NotBlank @Size(min = 2, max = 150) String name,
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Size(min = 10, max = 4000) String reason,
    @NotBlank @Size(max = 40) String requestedRole,
    @AssertTrue boolean reviewConfirmed,
    @AssertTrue boolean privacyNoticeAcknowledged) {}
