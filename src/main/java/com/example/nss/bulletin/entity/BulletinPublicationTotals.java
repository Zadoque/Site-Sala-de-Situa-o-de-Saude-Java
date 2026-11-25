package com.example.nss.bulletin.entity;

import java.time.OffsetDateTime;

public record BulletinPublicationTotals(long groups, long cases, OffsetDateTime publishedAt) {}
