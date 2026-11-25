package com.example.nss.institutional.repository;

import java.util.UUID;

public record BrandAssetRow(
    UUID id, String institutionCode, String originUrl, String rightsReference, int version) {}
