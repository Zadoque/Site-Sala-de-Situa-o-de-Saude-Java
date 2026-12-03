package com.example.nss.veterinary.dto.response;

import java.util.List;

public record ClinicPageResponse(
    List<ClinicResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext) {}
