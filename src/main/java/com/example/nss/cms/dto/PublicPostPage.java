package com.example.nss.cms.dto;

import java.util.List;

public record PublicPostPage(
    List<PublicPostResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext) {}
