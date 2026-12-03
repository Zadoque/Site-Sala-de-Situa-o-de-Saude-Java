package com.example.nss.analytics.repository;

import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.Geography;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EpidemiologyRepository {
  private static final String MUNICIPALITY_PARAMETER = "municipalityCode";
  private final NamedParameterJdbcTemplate jdbc;
  private final String yearColumn;
  private final String monthColumn;

  public EpidemiologyRepository(
      @Qualifier("analyticsJdbcTemplate") org.springframework.jdbc.core.JdbcTemplate template,
      @org.springframework.beans.factory.annotation.Value("${analytics.schema.year-column:year}")
          String yearColumn,
      @org.springframework.beans.factory.annotation.Value("${analytics.schema.month-column:month}")
          String monthColumn) {
    this.jdbc = new NamedParameterJdbcTemplate(template);
    this.yearColumn = identifier(yearColumn);
    this.monthColumn = identifier(monthColumn);
  }

  public List<TerritoryAggregate> aggregate(
      EpidemiologyFilterRequest f, Geography geography, List<String> mappedIds) {
    String territory =
        switch (geography) {
          case REGION ->
              "CASE WHEN SUBSTRING(f.cd_mun,1,2) IN ('11','12','13','14','15','16','17') THEN 'N' WHEN SUBSTRING(f.cd_mun,1,2) IN ('21','22','23','24','25','26','27','28','29') THEN 'NE' WHEN SUBSTRING(f.cd_mun,1,2) IN ('31','32','33','35') THEN 'SE' WHEN SUBSTRING(f.cd_mun,1,2) IN ('41','42','43') THEN 'S' ELSE 'CO' END";
          case STATE -> "SUBSTRING(f.cd_mun,1,2)";
          case MUNICIPALITY -> "f.cd_mun";
          case DISTRICT -> "f.notification_district_id";
          case NEIGHBORHOOD -> "f.notification_neighborhood_id";
        };
    StringBuilder sql =
        new StringBuilder("SELECT ")
            .append(territory)
            .append(
                " AS code, SUM(f.cases_total) AS total FROM analytics.fato_casos f" + " WHERE 1=1");
    MapSqlParameterSource p = parameters(f, sql);
    if (geography == Geography.MUNICIPALITY && f.municipalityCode() != null) {
      sql.append(" AND f.cd_mun = :" + MUNICIPALITY_PARAMETER);
      p.addValue(MUNICIPALITY_PARAMETER, f.municipalityCode());
    }
    appendAreaFilter(f, sql, p);
    if (geography != Geography.MUNICIPALITY && f.municipalityCode() != null) {
      sql.append(" AND f.cd_mun = :" + MUNICIPALITY_PARAMETER);
      p.addValue(MUNICIPALITY_PARAMETER, f.municipalityCode());
    }
    if ((geography == Geography.DISTRICT || geography == Geography.NEIGHBORHOOD)
        && f.districtCode() != null) {
      sql.append(" AND f.notification_district_id = :districtCode");
      p.addValue("districtCode", f.districtCode());
    }
    sql.append(currentPublicationClause(f));
    sql.append(" AND ")
        .append(mappedPredicate(geography, mappedIds, p))
        .append(" GROUP BY ")
        .append(territory);
    return jdbc.query(sql.toString(), p, EpidemiologyRowMapper.territoryAggregate());
  }

  public EpidemiologyTotals totals(
      EpidemiologyFilterRequest f, Geography geography, List<String> mappedIds) {
    MapSqlParameterSource territoryParams = new MapSqlParameterSource();
    String mapped = mappedPredicate(geography, mappedIds, territoryParams);
    StringBuilder sql =
        new StringBuilder("SELECT COALESCE(SUM(f.cases_total),0) AS total, COALESCE(SUM(CASE WHEN ")
            .append(mapped)
            .append(
                " THEN f.cases_total ELSE 0 END),0) AS mapped FROM analytics.fato_casos f"
                    + " WHERE 1=1");
    MapSqlParameterSource p = parameters(f, sql);
    p.addValues(territoryParams.getValues());
    if (f.municipalityCode() != null) {
      sql.append(" AND f.cd_mun = :municipalityCode");
      p.addValue(MUNICIPALITY_PARAMETER, f.municipalityCode());
    }
    appendAreaFilter(f, sql, p);
    if ((geography == Geography.DISTRICT || geography == Geography.NEIGHBORHOOD)
        && f.districtCode() != null) {
      sql.append(" AND f.notification_district_id = :districtCode");
      p.addValue("districtCode", f.districtCode());
    }
    sql.append(currentPublicationClause(f));
    return jdbc.queryForObject(
        sql.toString(),
        p,
        (resultSet, rowNumber) ->
            new EpidemiologyTotals(resultSet.getLong("total"), resultSet.getLong("mapped")));
  }

  public EpidemiologyTotals notificationUnitTotals(EpidemiologyFilterRequest f) {
    StringBuilder sql =
        new StringBuilder(
            "SELECT COALESCE(SUM(f.cases_total),0) AS total, "
                + "COALESCE(SUM(CASE WHEN f.notification_territory_status <> "
                + "'UNMAPPED_NOTIFICATION_UNIT' THEN f.cases_total ELSE 0 END),0) AS mapped "
                + "FROM analytics.fato_casos f WHERE 1=1");
    MapSqlParameterSource p = parameters(f, sql);
    if (f.municipalityCode() != null) {
      sql.append(" AND f.cd_mun = :municipalityCode");
      p.addValue(MUNICIPALITY_PARAMETER, f.municipalityCode());
    }
    appendAreaFilter(f, sql, p);
    sql.append(currentPublicationClause(f));
    return jdbc.queryForObject(
        sql.toString(),
        p,
        (resultSet, rowNumber) ->
            new EpidemiologyTotals(resultSet.getLong("total"), resultSet.getLong("mapped")));
  }

  public List<DiseaseRow> diseases() {
    return jdbc.query(
        "SELECT codigo AS code, nome AS name FROM analytics.dim_doenca ORDER BY codigo",
        java.util.Map.of(),
        EpidemiologyRowMapper.disease());
  }

  private String mappedPredicate(
      Geography geography, List<String> mappedIds, MapSqlParameterSource p) {
    if (geography == Geography.NEIGHBORHOOD) {
      String mappedNeighborhoods =
          mappedIds.isEmpty() ? "FALSE" : "f.notification_neighborhood_id IN (:mappedIds)";
      if (!mappedIds.isEmpty()) p.addValue("mappedIds", mappedIds);
      return "f.notification_territory_status IN ('NOTIFICATION_NEIGHBORHOOD','NOTIFICATION_NEIGHBORHOOD_NAME_ONLY')"
          + " AND ("
          + mappedNeighborhoods
          + " OR f.notification_neighborhood_id LIKE 'CNES_BAIRRO:%')";
    }
    if (mappedIds.isEmpty()) return "FALSE";
    p.addValue("mappedIds", mappedIds);
    return switch (geography) {
      case MUNICIPALITY -> "f.cd_mun IN (:mappedIds)";
      case DISTRICT ->
          "f.notification_district_id IN (:mappedIds) AND f.notification_territory_status IN ('NOTIFICATION_DISTRICT_ONLY','NOTIFICATION_NEIGHBORHOOD','NOTIFICATION_NEIGHBORHOOD_NAME_ONLY')";
      case NEIGHBORHOOD ->
          "f.notification_neighborhood_id IN (:mappedIds) AND f.notification_territory_status = 'NOTIFICATION_NEIGHBORHOOD'";
      case REGION, STATE -> "TRUE";
    };
  }

  /** Restringe os fatos ao lote atualmente publicado pela pipeline. */
  private String currentPublicationClause(EpidemiologyFilterRequest f) {
    if (f.disease() != null && f.year() != null && f.municipalityCode() != null) {
      return " AND f.batch_id = ("
          + "SELECT current_publication.batch_id"
          + " FROM analytics.pipeline_current_publication current_publication"
          + " WHERE current_publication.disease_codigo = :disease"
          + " AND current_publication.ano = :year"
          + " AND current_publication.cd_mun = :municipalityCode"
          + ")";
    }
    return currentPublicationPredicate();
  }

  private String currentPublicationPredicate() {
    return " AND EXISTS ("
        + "SELECT 1 FROM analytics.pipeline_current_publication current_publication"
        + " WHERE current_publication.disease_codigo = f.disease_codigo"
        + " AND current_publication.ano = f.ano"
        + " AND current_publication.cd_mun = f.cd_mun"
        + " AND current_publication.batch_id = f.batch_id"
        + ")";
  }

  /** Lê somente o catálogo materializado pela publicação Gold. */
  public List<MetadataCatalogRow> metadataCatalog() {
    return jdbc.query(
        "SELECT disease_codigo AS disease, ano AS year, available_months, municipality_only "
            + "FROM analytics.pipeline_metadata_current "
            + "ORDER BY disease_codigo, ano",
        java.util.Map.of(),
        EpidemiologyRowMapper.metadataCatalog());
  }

  public boolean temporalScopePublished(EpidemiologyFilterRequest f) {
    MapSqlParameterSource parameters =
        new MapSqlParameterSource()
            .addValue("disease", f.disease(), java.sql.Types.VARCHAR)
            .addValue("year", f.year(), java.sql.Types.INTEGER)
            .addValue("month", f.month(), java.sql.Types.INTEGER);
    StringBuilder sql =
        new StringBuilder(
            "SELECT EXISTS (SELECT 1 FROM analytics.pipeline_metadata_current m "
                + "WHERE (:disease IS NULL OR m.disease_codigo = :disease) "
                + "AND (:year IS NULL OR m.ano = :year) "
                + "AND (:month IS NULL OR :month = ANY(m.available_months))");
    if (f.municipalityCode() != null || f.ufCode() != null || f.regionCode() != null) {
      sql.append(
          " AND EXISTS (SELECT 1 FROM analytics.pipeline_current_publication f "
              + "WHERE f.disease_codigo = m.disease_codigo AND f.ano = m.ano");
      if (f.municipalityCode() != null) {
        sql.append(" AND f.cd_mun = :municipalityCode");
        parameters.addValue(MUNICIPALITY_PARAMETER, f.municipalityCode());
      }
      appendAreaFilter(f, sql, parameters);
      sql.append(")");
    }
    return Boolean.TRUE.equals(
        jdbc.queryForObject(sql.append(")").toString(), parameters, Boolean.class));
  }

  public String publicationFingerprint() {
    return jdbc.queryForObject(
        "SELECT COALESCE(md5(string_agg(concat_ws('|', disease_codigo, ano, cd_mun, batch_id, source_extracted_timestamp, added_at), '|' ORDER BY disease_codigo, ano, cd_mun)), 'UNAVAILABLE') FROM analytics.pipeline_current_publication",
        java.util.Map.of(),
        String.class);
  }

  public PublicationMetadataRow publicationMetadata(EpidemiologyFilterRequest f) {
    if (f.disease() == null || f.year() == null) return null;
    StringBuilder sql =
        new StringBuilder(
            "SELECT source_extracted_timestamp, added_at "
                + "FROM analytics.pipeline_current_publication "
                + "WHERE disease_codigo = :disease AND ano = :year");
    MapSqlParameterSource parameters =
        new MapSqlParameterSource().addValue("disease", f.disease()).addValue("year", f.year());
    if (f.municipalityCode() != null) {
      sql.append(" AND cd_mun = :municipalityCode");
      parameters.addValue("municipalityCode", f.municipalityCode());
    }
    if (f.ufCode() != null) {
      sql.append(" AND SUBSTRING(cd_mun,1,2) = :ufCode");
      parameters.addValue("ufCode", f.ufCode());
    }
    if (f.regionCode() != null) {
      sql.append(" AND SUBSTRING(cd_mun,1,2) IN (:regionUfs)");
      parameters.addValue("regionUfs", regionUfs(f.regionCode()));
    }
    sql.append(" ORDER BY added_at LIMIT 1");
    return jdbc
        .query(
            sql.toString(),
            parameters,
            (resultSet, rowNumber) ->
                new PublicationMetadataRow(
                    resultSet.getTimestamp("source_extracted_timestamp").toInstant(),
                    resultSet.getTimestamp("added_at").toInstant()))
        .stream()
        .findFirst()
        .orElse(null);
  }

  private MapSqlParameterSource parameters(EpidemiologyFilterRequest f, StringBuilder sql) {
    MapSqlParameterSource p = new MapSqlParameterSource();
    if (f.disease() != null) {
      sql.append(" AND f.disease_codigo = :disease");
      p.addValue("disease", f.disease());
    }
    if (f.year() != null) {
      sql.append(" AND f.").append(yearColumn).append(" = :year");
      p.addValue("year", f.year());
    }
    if (f.month() != null) {
      sql.append(" AND f.").append(monthColumn).append(" = :month");
      p.addValue("month", f.month());
    }
    sql.append(" AND f.cd_sexo IN (:sexes)");
    p.addValue("sexes", f.sex() == null ? List.of("M", "F", "I") : List.of(f.sex()));
    if (f.ageBand() != null) {
      sql.append(" AND f.age_band = :ageBand");
      p.addValue("ageBand", f.ageBand());
    }
    return p;
  }

  private void appendAreaFilter(
      EpidemiologyFilterRequest f, StringBuilder sql, MapSqlParameterSource p) {
    if (f.ufCode() != null) {
      sql.append(" AND SUBSTRING(f.cd_mun,1,2) = :ufCode");
      p.addValue("ufCode", f.ufCode());
    }
    if (f.regionCode() != null) {
      sql.append(" AND SUBSTRING(f.cd_mun,1,2) IN (:regionUfs)");
      p.addValue("regionUfs", regionUfs(f.regionCode()));
    }
  }

  private List<String> regionUfs(String region) {
    return switch (region) {
      case "N" -> List.of("11", "12", "13", "14", "15", "16", "17");
      case "NE" -> List.of("21", "22", "23", "24", "25", "26", "27", "28", "29");
      case "SE" -> List.of("31", "32", "33", "35");
      case "S" -> List.of("41", "42", "43");
      default -> List.of("50", "51", "52", "53");
    };
  }

  private static String identifier(String value) {
    if (!value.matches("[A-Za-z_][A-Za-z0-9_]*"))
      throw new IllegalArgumentException("Identificador SQL inválido");
    return value;
  }
}
