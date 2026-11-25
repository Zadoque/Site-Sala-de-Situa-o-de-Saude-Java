package com.example.nss.cms.dto.response;

import java.util.List;

public record PublicPostPageResponse(
    List<PublicPostResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext) {}
