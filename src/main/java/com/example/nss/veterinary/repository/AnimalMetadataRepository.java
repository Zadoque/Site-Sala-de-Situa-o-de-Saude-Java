package com.example.nss.veterinary.repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalMetadataRepository {
  private final JdbcTemplate jdbc;

  public AnimalMetadataRepository(@Qualifier("analyticsJdbcTemplate") JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<AnimalMetadataSnapshot> current(String sourceDataset) {
    return jdbc
        .query(
            "SELECT source_dataset, publication_fingerprint, geographic_level, geographic_basis, total_cases, mapped_cases, unknown_territory_cases, unknown_age_cases, unavailable_dimensions, available_years, published_at FROM analytics_animal.pipeline_metadata_current WHERE source_dataset=?",
            (rs, row) -> map(rs),
            sourceDataset)
        .stream()
        .findFirst();
  }

  private AnimalMetadataSnapshot map(ResultSet rs) throws java.sql.SQLException {
    return new AnimalMetadataSnapshot(
        rs.getString("source_dataset"),
        rs.getString("publication_fingerprint"),
        rs.getString("geographic_level"),
        rs.getString("geographic_basis"),
        rs.getLong("total_cases"),
        rs.getLong("mapped_cases"),
        rs.getLong("unknown_territory_cases"),
        rs.getLong("unknown_age_cases"),
        dimensions(rs.getArray("unavailable_dimensions")),
        years(rs.getArray("available_years")),
        rs.getObject("published_at", java.time.OffsetDateTime.class));
  }

  private List<Integer> years(Array value) throws java.sql.SQLException {
    if (value == null || value.getArray() == null) return List.of();
    return Arrays.stream((Object[]) value.getArray())
        .map(valueItem -> ((Number) valueItem).intValue())
        .toList();
  }

  private List<String> dimensions(Array value) throws java.sql.SQLException {
    if (value == null || value.getArray() == null) return List.of();
    return Arrays.stream((Object[]) value.getArray()).map(String::valueOf).toList();
  }
}
