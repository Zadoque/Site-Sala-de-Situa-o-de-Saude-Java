package com.example.nss.veterinary.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record ClinicInvitationRequest(@NotBlank @Email String email, String reason) {}
