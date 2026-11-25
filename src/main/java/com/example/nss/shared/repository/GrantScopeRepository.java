package com.example.nss.shared.repository;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class GrantScopeRepository {
  private final JdbcTemplate jdbc;

  public GrantScopeRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<String> activeScopes(long userId, String permission) {
    return jdbc.queryForList(
        "SELECT COALESCE(scope_type, '') || ':' || COALESCE(scope_id, '') FROM identity.user_grants WHERE user_id = ? AND permission_code = ? AND status = 'ACTIVE'",
        String.class,
        userId,
        permission);
  }
}
