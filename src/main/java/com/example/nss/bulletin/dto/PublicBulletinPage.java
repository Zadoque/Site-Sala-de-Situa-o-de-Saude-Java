package com.example.nss.bulletin.dto;

import java.util.List;

public record PublicBulletinPage(List<PublicBulletinResponse> items, int page, int size, long totalElements,
    int totalPages, boolean hasNext) {}
