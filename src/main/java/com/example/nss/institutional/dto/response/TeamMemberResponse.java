package com.example.nss.institutional.dto.response;

import java.util.List;
import java.util.UUID;

public record TeamMemberResponse(
    String id,
    String displayName,
    String role,
    String description,
    UUID photoAssetId,
    List<String> socialLinks,
    boolean visible) {}
