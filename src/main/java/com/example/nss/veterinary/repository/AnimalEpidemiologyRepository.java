package com.example.nss.veterinary.repository;

import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalEpidemiologyRepository {
  private final JdbcTemplate analyticsJdbc;

  public AnimalEpidemiologyRepository(
      @Qualifier("analyticsJdbcTemplate") JdbcTemplate analyticsJdbc) {
    this.analyticsJdbc = analyticsJdbc;
  }

  public List<AnimalMapAggregate> clinicalSummary(String competence, Integer species) {
    return analyticsJdbc.query(
        "SELECT municipality_ibge,COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_WEB_VERIFIED' AND batch_id=(SELECT batch_id FROM analytics_animal.pipeline_metadata_current WHERE source_dataset='VET_WEB_VERIFIED') AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND (CAST(? AS integer) IS NULL OR species_code=?) AND municipality_ibge IS NOT NULL GROUP BY municipality_ibge ORDER BY municipality_ibge",
        (rs, row) -> new AnimalMapAggregate(rs.getString(1), rs.getLong(2)),
        competence,
        competence,
        species,
        species);
  }

  public long clinicalTotal(String competence, Integer species) {
    return analyticsJdbc.queryForObject(
        "SELECT COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_WEB_VERIFIED' AND batch_id=(SELECT batch_id FROM analytics_animal.pipeline_metadata_current WHERE source_dataset='VET_WEB_VERIFIED') AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND (CAST(? AS integer) IS NULL OR species_code=?)",
        Long.class,
        competence,
        competence,
        species,
        species);
  }

  public long clinicalUnknownAgeTotal(String competence, Integer species) {
    return analyticsJdbc.queryForObject(
        "SELECT COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_WEB_VERIFIED' AND batch_id=(SELECT batch_id FROM analytics_animal.pipeline_metadata_current WHERE source_dataset='VET_WEB_VERIFIED') AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND (CAST(? AS integer) IS NULL OR species_code=?) AND age_band='Não informado'",
        Long.class,
        competence,
        competence,
        species,
        species);
  }

  public List<AnimalMapAggregate> clinicalExport(String competence) {
    return analyticsJdbc.query(
        "SELECT municipality_ibge,COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_WEB_VERIFIED' AND batch_id=(SELECT batch_id FROM analytics_animal.pipeline_metadata_current WHERE source_dataset='VET_WEB_VERIFIED') AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND municipality_ibge IS NOT NULL GROUP BY municipality_ibge ORDER BY municipality_ibge",
        (rs, row) -> new AnimalMapAggregate(rs.getString(1), rs.getLong(2)),
        competence,
        competence);
  }
}
