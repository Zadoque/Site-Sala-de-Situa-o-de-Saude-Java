package com.example.nss.veterinary.dto.request;

import jakarta.validation.constraints.NotBlank;

public record InvitationAcceptRequest(@NotBlank String token) {}
