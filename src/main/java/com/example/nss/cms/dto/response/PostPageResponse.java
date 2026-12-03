package com.example.nss.cms.dto.response;

import java.util.List;

public record PostPageResponse(
    List<PostResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext) {}
