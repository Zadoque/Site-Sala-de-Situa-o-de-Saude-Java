package com.example.nss.institutional.repository;

import java.time.OffsetDateTime;

public record LegalRevisionRow(
    String documentSlug, String html, int revisionNumber, OffsetDateTime publishedAt) {}
