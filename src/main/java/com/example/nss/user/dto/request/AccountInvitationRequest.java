package com.example.nss.user.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record AccountInvitationRequest(
    @Email @NotBlank String email,
    @NotBlank
        @Pattern(
            regexp =
                "CHEFE_GERAL|ADMINISTRADOR|AGENTE_EPIDEMIOLOGICO|ANALISTA_DADOS|ESCRITOR_CHEFE|ESCRITOR|REPRESENTANTE_CLINICA|REPRESENTANTE_MUNICIPAL|USUARIO_COMUM")
        String role) {}
