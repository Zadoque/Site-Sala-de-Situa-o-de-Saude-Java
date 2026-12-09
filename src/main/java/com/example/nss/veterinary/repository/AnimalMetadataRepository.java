package com.example.nss.veterinary.repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalMetadataRepository {
  private static final String HISTORICAL_SOURCE = "ESPORO_HISTORICAL_GABRIEL";
  private static final String CLINICAL_SOURCE = "VET_WEB_VERIFIED";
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

  public Map<String, List<Integer>> availableMonthsByYear(String sourceDataset) {
    String table =
        switch (sourceDataset) {
          case HISTORICAL_SOURCE -> "analytics_animal.fato_esporo_historical";
          case CLINICAL_SOURCE -> "analytics_animal.fato_clinical";
          default -> throw new IllegalArgumentException("sourceDataset inválido");
        };
    Map<String, List<Integer>> months = new LinkedHashMap<>();
    jdbc.query(
        "SELECT f.ano, f.mes FROM "
            + table
            + " f JOIN analytics_animal.pipeline_metadata_current p "
            + "ON p.source_dataset=f.source_dataset AND p.batch_id=f.batch_id "
            + "WHERE f.source_dataset=? AND f.date_status='AVAILABLE' "
            + "AND f.ano IS NOT NULL AND f.mes BETWEEN 1 AND 12 "
            + "GROUP BY f.ano, f.mes ORDER BY f.ano, f.mes",
        rs -> {
          months
              .computeIfAbsent(Integer.toString(rs.getInt("ano")), ignored -> new ArrayList<>())
              .add(rs.getInt("mes"));
        },
        sourceDataset);
    return months;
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
