package com.example.nss.user.dto.response;

import java.util.List;

public record UserSummaryResponse(
    Long id,
    String displayName,
    String email,
    List<String> roles,
    List<String> permissions,
    Long accountVersion,
    boolean active,
    List<GrantSummaryResponse> grants) {}
