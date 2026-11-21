package com.example.nss.veterinary.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record ClinicInvitationInput(@NotBlank @Email String email, String reason) {}
