package com.example.nss.user.dto.response;

import java.util.List;

public record AccessRequestPageResponse(
    List<AccessRequestStatusResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext) {}
