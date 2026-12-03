package com.example.nss.user.dto.response;

import jakarta.validation.constraints.NotNull;
import java.util.List;

public record AccessRequestPageResponse(
    @NotNull List<AccessRequestStatusResponse> items,
    @NotNull int page,
    @NotNull int size,
    @NotNull long totalElements,
    @NotNull int totalPages,
    @NotNull boolean hasNext) {}
