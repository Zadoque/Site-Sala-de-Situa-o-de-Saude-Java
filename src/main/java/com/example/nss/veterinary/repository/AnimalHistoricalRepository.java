package com.example.nss.veterinary.repository;

import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalHistoricalRepository {
  private static final String SOURCE = "ESPORO_HISTORICAL_GABRIEL";
  private final JdbcTemplate jdbc;

  public AnimalHistoricalRepository(@Qualifier("analyticsJdbcTemplate") JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<AnimalHistoricalAggregate> summary(String competence, Integer species) {
    return jdbc.query(
        "SELECT notification_municipality_ibge,COALESCE(sum(cases_total),0) "
            + "FROM analytics_animal.fato_esporo_historical "
            + "WHERE source_dataset=? "
            + "AND batch_id=(SELECT batch_id FROM analytics_animal.pipeline_metadata_current WHERE source_dataset=?) "
            + "AND (CAST(? AS text) IS NULL OR to_char(notification_date,'YYYY-MM')=?) "
            + "AND (CAST(? AS integer) IS NULL OR species_code=?) "
            + "AND notification_municipality_ibge IS NOT NULL "
            + "GROUP BY notification_municipality_ibge ORDER BY notification_municipality_ibge",
        (rs, row) -> new AnimalHistoricalAggregate(rs.getString(1), rs.getLong(2)),
        SOURCE,
        SOURCE,
        competence,
        competence,
        species,
        species);
  }

  public long total(String competence, Integer species) {
    Long value =
        jdbc.queryForObject(
            "SELECT COALESCE(sum(cases_total),0) FROM analytics_animal.fato_esporo_historical "
                + "WHERE source_dataset=? "
                + "AND batch_id=(SELECT batch_id FROM analytics_animal.pipeline_metadata_current WHERE source_dataset=?) "
                + "AND (CAST(? AS text) IS NULL OR to_char(notification_date,'YYYY-MM')=?) "
                + "AND (CAST(? AS integer) IS NULL OR species_code=?)",
            Long.class,
            SOURCE,
            SOURCE,
            competence,
            competence,
            species,
            species);
    return value == null ? 0 : value;
  }

  public long unknownAgeTotal(String competence, Integer species) {
    Long value =
        jdbc.queryForObject(
            "SELECT COALESCE(sum(cases_total),0) FROM analytics_animal.fato_esporo_historical "
                + "WHERE source_dataset=? "
                + "AND batch_id=(SELECT batch_id FROM analytics_animal.pipeline_metadata_current WHERE source_dataset=?) "
                + "AND (CAST(? AS text) IS NULL OR to_char(notification_date,'YYYY-MM')=?) "
                + "AND (CAST(? AS integer) IS NULL OR species_code=?) "
                + "AND age_band_code=0",
            Long.class,
            SOURCE,
            SOURCE,
            competence,
            competence,
            species,
            species);
    return value == null ? 0 : value;
  }
}
