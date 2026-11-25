package com.example.nss.cms.dto.response;

import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import java.util.List;

public record PublicSearchResponse(
    List<PublicPostResponse> posts,
    List<PublicBulletinResponse> bulletins,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext) {}
