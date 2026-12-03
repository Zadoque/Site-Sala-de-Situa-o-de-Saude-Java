package com.example.nss.user.dto.response;

import com.example.nss.user.entity.AccountType;
import java.time.Instant;
import java.util.List;

public record ManagedUserResponse(
    Long id,
    String email,
    String name,
    AccountType accountType,
    boolean active,
    boolean firstAccessPending,
    Instant passwordCreatedAt,
    List<String> roles,
    List<String> permissions,
    List<GrantSummaryResponse> grants) {}
