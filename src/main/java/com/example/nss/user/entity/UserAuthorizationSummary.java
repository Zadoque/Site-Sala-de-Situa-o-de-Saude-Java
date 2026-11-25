package com.example.nss.user.entity;

import java.util.List;

public record UserAuthorizationSummary(
    Long id,
    String displayName,
    String email,
    List<String> roles,
    List<String> permissions,
    Long accountVersion,
    boolean active,
    List<GrantSummary> grants) {}
