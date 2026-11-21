package com.example.nss.veterinary.dto;

import jakarta.validation.constraints.NotBlank;

public record InvitationAcceptInput(@NotBlank String token) {}
