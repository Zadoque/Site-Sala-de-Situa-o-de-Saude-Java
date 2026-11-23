package com.example.nss.user.dto.response;

import com.example.nss.user.entity.AccountType;
import java.time.Instant;
import java.util.List;
import com.example.nss.user.entity.GrantSummary;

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
    List<GrantSummary> grants) {
  public ManagedUserResponse(Long id, String email, String name, AccountType accountType,
      boolean active, boolean firstAccessPending, Instant passwordCreatedAt) {
    this(id, email, name, accountType, active, firstAccessPending, passwordCreatedAt, List.of(), List.of(), List.of());
  }

  public ManagedUserResponse(Long id, String email, String name, AccountType accountType,
      boolean active, boolean firstAccessPending, Instant passwordCreatedAt,
      List<String> roles, List<String> permissions) {
    this(id, email, name, accountType, active, firstAccessPending, passwordCreatedAt, roles, permissions, List.of());
  }
}
