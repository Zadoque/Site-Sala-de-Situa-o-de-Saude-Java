package com.example.nss.municipal.dto.response;

import java.util.List;

public record MunicipalUploadPageResponse(
    List<MunicipalUploadResponse> items, int page, int size, long totalElements) {}
