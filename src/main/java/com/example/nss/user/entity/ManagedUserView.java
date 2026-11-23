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
    List<GrantSummary> grants) {
  public ManagedUserView(Long id, String email, String name, AccountType accountType,
      boolean active, boolean firstAccessPending, Instant passwordCreatedAt) {
    this(id, email, name, accountType, active, firstAccessPending, passwordCreatedAt, List.of(), List.of(), List.of());
  }

  public ManagedUserView(Long id, String email, String name, AccountType accountType,
      boolean active, boolean firstAccessPending, Instant passwordCreatedAt,
      List<String> roles, List<String> permissions) {
    this(id, email, name, accountType, active, firstAccessPending, passwordCreatedAt, roles, permissions, List.of());
  }
}
