package com.example.nss.shared.service;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CacheEpochService {
  private final JdbcTemplate jdbc;
  public void bump(String namespace) {
    if (!java.util.Set.of("posts", "bulletins", "institutional", "legal").contains(namespace)) throw new IllegalArgumentException("namespace inválido");
    jdbc.update("UPDATE operational.cache_epochs SET epoch=epoch+1,updated_at=now() WHERE namespace=?", namespace);
  }
  public Map<String,Long> current() {
    Map<String,Long> result = new LinkedHashMap<>();
    jdbc.query("SELECT namespace,epoch FROM operational.cache_epochs ORDER BY namespace",
        (org.springframework.jdbc.core.RowCallbackHandler) rs -> result.put(rs.getString(1), rs.getLong(2)));
    return result;
  }
}
