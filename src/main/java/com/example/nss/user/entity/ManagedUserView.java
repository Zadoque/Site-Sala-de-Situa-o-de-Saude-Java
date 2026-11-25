package com.example.nss.user.entity;

import java.time.Instant;
import java.util.List;

public record ManagedUserView(
    Long id,
    String email,
    String name,
    AccountType accountType,
    boolean active,
    boolean firstAccessPending,
    Instant passwordCreatedAt,
    List<String> roles,
    List<String> permissions,
    List<GrantSummary> grants) {}
