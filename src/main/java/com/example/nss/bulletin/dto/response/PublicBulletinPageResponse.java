package com.example.nss.bulletin.dto.response;

import java.util.List;

public record PublicBulletinPageResponse(
    List<PublicBulletinResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext) {}
