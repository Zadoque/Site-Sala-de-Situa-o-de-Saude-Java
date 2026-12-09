package com.example.nss.veterinary.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PostalCodeRepository {
  private final JdbcTemplate jdbc;

  public PostalCodeRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public PostalCodeRow findCached(String postalCode) {
    return jdbc
        .query(
            "SELECT street,neighborhood,city,state,source FROM veterinary.postal_code_cache WHERE postal_code=? AND expires_at>now()",
            (rs, row) ->
                new PostalCodeRow(
                    postalCode,
                    rs.getString(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getString(5)),
            postalCode)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public void cache(PostalCodeRow value) {
    jdbc.update(
        "INSERT INTO veterinary.postal_code_cache(postal_code,street,neighborhood,city,state,source,expires_at) VALUES(?,?,?,?,?,?,now()+interval '30 days') ON CONFLICT(postal_code) DO UPDATE SET street=excluded.street,neighborhood=excluded.neighborhood,city=excluded.city,state=excluded.state,source=excluded.source,fetched_at=now(),expires_at=excluded.expires_at",
        value.postalCode(),
        value.street(),
        value.neighborhood(),
        value.city(),
        value.state(),
        value.source());
  }

  public record PostalCodeRow(
      String postalCode,
      String street,
      String neighborhood,
      String city,
      String state,
      String source) {}
}
