package com.example.nss.analytics.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.Geography;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class EpidemiologyRepositoryPostgresIT {
  @Container
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

  private JdbcTemplate jdbc;
  private EpidemiologyRepository repository;

  @BeforeEach
  void createSchema() {
    jdbc =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    jdbc.execute("DROP SCHEMA IF EXISTS analytics CASCADE");
    jdbc.execute("CREATE SCHEMA analytics");
    jdbc.execute(
        "CREATE TABLE analytics.fato_casos (disease_codigo VARCHAR, ano INT, mes INT, cd_mun VARCHAR, "
            + "notification_district_id VARCHAR, notification_neighborhood_id VARCHAR, "
            + "notification_territory_status VARCHAR, cases_total INT, cd_sexo VARCHAR, age_band VARCHAR, batch_id VARCHAR)");
    jdbc.update(
        "INSERT INTO analytics.fato_casos VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        "DENG",
        2024,
        3,
        "3301009",
        "CG_DIST_SEDE",
        "CG_NH_CENTRO",
        "NOTIFICATION_NEIGHBORHOOD",
        4,
        "F",
        "20_39",
        "20261104T000000Z");
    jdbc.execute(
        "CREATE TABLE analytics.pipeline_current_publication (disease_codigo VARCHAR, ano INT, cd_mun VARCHAR, batch_id VARCHAR, source_extracted_timestamp TIMESTAMPTZ, added_at TIMESTAMPTZ)");
    jdbc.execute(
        "CREATE TABLE analytics.pipeline_metadata_current (disease_codigo VARCHAR, ano INT, batch_id VARCHAR, available_months SMALLINT[], municipality_only BOOLEAN, source_extracted_at TIMESTAMPTZ, published_at TIMESTAMPTZ)");
    jdbc.execute("CREATE TABLE analytics.dim_doenca (codigo VARCHAR, nome VARCHAR)");
    jdbc.update("INSERT INTO analytics.dim_doenca VALUES ('DENG', 'Dengue')");
    jdbc.update(
        "INSERT INTO analytics.pipeline_current_publication VALUES (?, ?, ?, ?, now(), now())",
        "DENG",
        2024,
        "3301009",
        "20261104T000000Z");
    jdbc.update(
        "INSERT INTO analytics.pipeline_metadata_current VALUES (?, ?, ?, ?, ?, now(), now())",
        "DENG",
        2024,
        "20261104T000000Z",
        new Short[] {3},
        false);
    repository = new EpidemiologyRepository(jdbc, "ano", "mes");
  }

  @Test
  void executesParameterizedTotalsAndMetadataAgainstPostgres() {
    var filter = new EpidemiologyFilterRequest("DENG", 2024, 3, "F", "20_39", "3301009", null);

    var totals = repository.totals(filter, Geography.DISTRICT, List.of("CG_DIST_SEDE"));

    assertEquals(4L, totals.total());
    assertEquals(4L, totals.mapped());
    assertEquals(
        List.of(2024), repository.metadataCatalog().stream().map(row -> row.year()).toList());
    org.junit.jupiter.api.Assertions.assertNotEquals(
        "UNAVAILABLE", repository.publicationFingerprint());
  }

  @Test
  void readsPublicationMetadataDiseaseCatalogAndNotificationCoverage() {
    jdbc.update(
        "INSERT INTO analytics.fato_casos VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        "DENG",
        2024,
        4,
        "3301009",
        null,
        null,
        "UNMAPPED_NOTIFICATION_UNIT",
        3,
        "F",
        "20_39",
        "20261104T000000Z");
    var filter = new EpidemiologyFilterRequest("DENG", 2024, null, null, null, "3301009", null);

    var publication = repository.publicationMetadata(filter);
    var notificationTotals = repository.notificationUnitTotals(filter);

    assertEquals("Dengue", repository.diseases().getFirst().name());
    assertEquals(List.of(3), repository.metadataCatalog().getFirst().availableMonths());
    assertEquals(7L, notificationTotals.total());
    assertEquals(4L, notificationTotals.mapped());
    org.junit.jupiter.api.Assertions.assertNotNull(publication);
    org.junit.jupiter.api.Assertions.assertNotNull(publication.addedAt());
    org.junit.jupiter.api.Assertions.assertNull(
        repository.publicationMetadata(
            new EpidemiologyFilterRequest(null, 2024, null, null, null, null, null)));
  }

  @Test
  void appliesUfAndRegionScopeToMunicipalityQueries() {
    addTerritory("3550308", "DENG", 6, "20261105T000000Z");
    addTerritory("3106200", "DENG", 5, "20261106T000000Z");
    var ufFilter =
        new EpidemiologyFilterRequest("DENG", 2024, null, null, null, null, null, "35", null);
    var regionFilter =
        new EpidemiologyFilterRequest("DENG", 2024, null, null, null, null, null, null, "S");
    var seFilter =
        new EpidemiologyFilterRequest("DENG", 2024, null, null, null, null, null, null, "SE");
    var districtFilter =
        new EpidemiologyFilterRequest(
            "DENG", 2024, null, null, null, null, "DIST_3550308", "35", null);

    assertEquals(
        6L, repository.totals(ufFilter, Geography.MUNICIPALITY, List.of("3550308")).total());
    assertEquals(
        0L, repository.totals(regionFilter, Geography.MUNICIPALITY, List.of("3301009")).total());
    assertEquals(6L, repository.notificationUnitTotals(ufFilter).total());
    assertEquals(15L, repository.notificationUnitTotals(seFilter).total());
    org.junit.jupiter.api.Assertions.assertNotNull(repository.publicationMetadata(ufFilter));
    assertEquals(null, repository.publicationMetadata(regionFilter));
    assertEquals(
        6L, repository.totals(districtFilter, Geography.DISTRICT, List.of("DIST_3550308")).total());
    assertEquals(
        List.of("DIST_3550308"),
        repository.aggregate(districtFilter, Geography.DISTRICT, List.of("DIST_3550308")).stream()
            .map(TerritoryAggregate::code)
            .toList());
  }

  private void addTerritory(String municipality, String disease, int count, String batch) {
    jdbc.update(
        "INSERT INTO analytics.fato_casos VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        disease,
        2024,
        3,
        municipality,
        "DIST_" + municipality,
        null,
        "NOTIFICATION_DISTRICT_ONLY",
        count,
        "F",
        "20_39",
        batch);
    jdbc.update(
        "INSERT INTO analytics.pipeline_current_publication VALUES (?, ?, ?, ?, now(), now())",
        disease,
        2024,
        municipality,
        batch);
  }
}
