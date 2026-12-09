package com.example.nss.shared.repository;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CacheEpochRepository {
  private final JdbcTemplate jdbc;

  public CacheEpochRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void increment(String namespace) {
    jdbc.update(
        "UPDATE operational.cache_epochs SET epoch=epoch+1,updated_at=now() WHERE namespace=?",
        namespace);
  }

  public Map<String, Long> current() {
    Map<String, Long> result = new LinkedHashMap<>();
    jdbc.query(
        "SELECT namespace,epoch FROM operational.cache_epochs ORDER BY namespace",
        (org.springframework.jdbc.core.RowCallbackHandler)
            rs -> result.put(rs.getString(1), rs.getLong(2)));
    return result;
  }
}
