package com.example.nss.institutional.dto.response;

import java.time.OffsetDateTime;

public record LegalResponse(String slug, String html, int revision, OffsetDateTime publishedAt) {}
