package com.example.nss.user.dto.response;

import java.util.List;
import com.example.nss.user.entity.GrantSummary;

public record UserSummaryResponse(Long id, String displayName, String email, List<String> roles,
    List<String> permissions, Long accountVersion, boolean active, List<GrantSummary> grants) {}
