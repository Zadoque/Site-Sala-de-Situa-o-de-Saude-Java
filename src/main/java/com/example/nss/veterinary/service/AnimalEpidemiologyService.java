package com.example.nss.veterinary.service;

import java.util.List;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class AnimalEpidemiologyService {
  private final JdbcTemplate jdbc;
  private final JdbcTemplate analyticsJdbc;

  public AnimalEpidemiologyService(JdbcTemplate jdbc) {
    this(jdbc, jdbc);
  }

  @Autowired
  public AnimalEpidemiologyService(JdbcTemplate jdbc, @Qualifier("analyticsJdbcTemplate") JdbcTemplate analyticsJdbc) {
    this.jdbc = jdbc;
    this.analyticsJdbc = analyticsJdbc;
  }

  public AnimalResponse summary(String source, String competence, Integer species) {
    if (!"VET_WEB_VERIFIED".equals(source) && !"VET_NOTIFICATION_CLINICAL".equals(source) && !"ESPORO_HISTORICAL_GABRIEL".equals(source)) throw new IllegalArgumentException("sourceDataset inválido");
    if ("ESPORO_HISTORICAL_GABRIEL".equals(source)) return empty(source, "MUNICIPALITY_OF_NOTIFICATION");
    if ("VET_NOTIFICATION_CLINICAL".equals(source)) return clinicalSummary(competence, species);
    String date = competence == null || competence.isBlank() ? null : competence.trim();
    String speciesFilter = species == null ? null : species.toString();
    List<MapItem> items = jdbc.query("SELECT municipality_ibge,COUNT(*) FROM veterinary.v_ingestion_eligible WHERE (? IS NULL OR to_char(notification_date,'YYYY-MM')=?) AND (? IS NULL OR species_code=?) AND municipality_ibge IS NOT NULL GROUP BY municipality_ibge ORDER BY municipality_ibge", (rs,row)->new MapItem(rs.getString(1),rs.getLong(2)),date,date,speciesFilter,speciesFilter);
    long eligible = jdbc.queryForObject("SELECT count(*) FROM veterinary.v_ingestion_eligible WHERE (? IS NULL OR to_char(notification_date,'YYYY-MM')=?) AND (? IS NULL OR species_code=?)",Long.class,date,date,speciesFilter,speciesFilter);
    long mapped = items.stream().mapToLong(MapItem::notificationsTotal).sum();
    return new AnimalResponse("notifications","ESPORO",source,"VET_WEB_VERIFIED_LIVE",null,"VET_NOTIFICATION_TERRITORY_V1","VET_NOTIFICATION_TERRITORY",items,new Coverage(eligible==mapped?"AVAILABLE":"PARTIAL",eligible,mapped,eligible-mapped),"Notificações não equivalem a casos confirmados.");
  }
  public AnimalResponse neighborhoods(String source, String competence) {
    if ("VET_NOTIFICATION_CLINICAL".equals(source)) return clinicalNeighborhoods(competence);
    if (!"VET_WEB_VERIFIED".equals(source)) return empty(source, "MUNICIPALITY_ONLY");
    String date = competence == null || competence.isBlank() ? null : competence.trim();
    List<MapItem> items = jdbc.query("SELECT neighborhood_id,COUNT(*) FROM veterinary.v_ingestion_eligible WHERE (? IS NULL OR to_char(notification_date,'YYYY-MM')=?) AND territory_basis IN ('ANIMAL_RESIDENCE_VERIFIED','ANIMAL_EXPOSURE_VERIFIED') AND neighborhood_id IS NOT NULL GROUP BY neighborhood_id ORDER BY neighborhood_id", (rs,row)->new MapItem(rs.getString(1),rs.getLong(2)),date,date);
    long eligible=jdbc.queryForObject("SELECT count(*) FROM veterinary.v_ingestion_eligible WHERE (? IS NULL OR to_char(notification_date,'YYYY-MM')=?) AND territory_basis IN ('ANIMAL_RESIDENCE_VERIFIED','ANIMAL_EXPOSURE_VERIFIED')",Long.class,date,date);
    long mapped=items.stream().mapToLong(MapItem::notificationsTotal).sum();
    return new AnimalResponse("notifications","ESPORO",source,"VET_WEB_VERIFIED_LIVE",null,"VET_NOTIFICATION_TERRITORY_V1","ANIMAL_RESIDENCE_OR_EXPOSURE_VERIFIED",items,new Coverage(eligible==mapped?"AVAILABLE":"PARTIAL",eligible,mapped,eligible-mapped),"Notificações não equivalem a casos confirmados.");
  }
  public java.util.Map<String,Object> metadata(String source) {
    if (!"VET_WEB_VERIFIED".equals(source) && !"VET_NOTIFICATION_CLINICAL".equals(source) && !"ESPORO_HISTORICAL_GABRIEL".equals(source)) throw new IllegalArgumentException("sourceDataset inválido");
    if ("ESPORO_HISTORICAL_GABRIEL".equals(source)) return java.util.Map.of("sourceDataset",source,"publicationFingerprint","UNAVAILABLE","coverage",java.util.Map.of("status","UNAVAILABLE","eligibleRecords",0,"mappedRecords",0,"unknownTerritoryRecords",0),"municipalityOnlyScopes",List.of("HISTORICAL"));
    if ("VET_NOTIFICATION_CLINICAL".equals(source)) return clinicalMetadata();
    List<Integer> years=jdbc.query("SELECT DISTINCT EXTRACT(YEAR FROM notification_date)::int FROM veterinary.v_ingestion_eligible WHERE notification_date IS NOT NULL ORDER BY 1",(rs,row)->rs.getInt(1));
    return java.util.Map.of("sourceDataset",source,"publicationFingerprint","VET_WEB_VERIFIED_LIVE","coverage",java.util.Map.of("status","AVAILABLE","eligibleRecords",jdbc.queryForObject("SELECT count(*) FROM veterinary.v_ingestion_eligible",Long.class),"mappedRecords",jdbc.queryForObject("SELECT count(*) FROM veterinary.v_ingestion_eligible WHERE municipality_ibge IS NOT NULL",Long.class),"unknownTerritoryRecords",jdbc.queryForObject("SELECT count(*) FROM veterinary.v_ingestion_eligible WHERE municipality_ibge IS NULL",Long.class)),"availableYears",years,"municipalityOnlyScopes",List.of());
  }
  public byte[] export(String source, String competence) {
    if ("VET_NOTIFICATION_CLINICAL".equals(source)) return clinicalExport(competence);
    if (!"VET_WEB_VERIFIED".equals(source)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY, "fonte histórica sem publicação exportável disponível");
    String date = competence == null || competence.isBlank() ? null : competence.trim();
    List<MapItem> items = jdbc.query("SELECT municipality_ibge,COUNT(*) FROM veterinary.v_ingestion_eligible WHERE (? IS NULL OR to_char(notification_date,'YYYY-MM')=?) AND municipality_ibge IS NOT NULL GROUP BY municipality_ibge ORDER BY municipality_ibge", (rs,row)->new MapItem(rs.getString(1),rs.getLong(2)),date,date);
    StringBuilder csv = new StringBuilder("\uFEFFmetric,sourceDataset,publicationFingerprint,territoryCode,notificationsTotal,disclaimer\n");
    for (MapItem item : items) csv.append("notifications,VET_WEB_VERIFIED,VET_WEB_VERIFIED_LIVE,").append(csvCell(item.territoryCode())).append(',').append(item.notificationsTotal()).append(",Notificações não equivalem a casos confirmados.\n");
    return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }
  private AnimalResponse clinicalSummary(String competence, Integer species) {
    String date = competence == null || competence.isBlank() ? null : competence.trim();
    List<MapItem> items = analyticsJdbc.query("SELECT municipality_ibge,COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL' AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND (CAST(? AS integer) IS NULL OR species_code=?) AND municipality_ibge IS NOT NULL GROUP BY municipality_ibge ORDER BY municipality_ibge", (rs,row)->new MapItem(rs.getString(1),rs.getLong(2)),date,date,species,species);
    long eligible = analyticsJdbc.queryForObject("SELECT COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL' AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND (CAST(? AS integer) IS NULL OR species_code=?)",Long.class,date,date,species,species);
    long mapped = items.stream().mapToLong(MapItem::notificationsTotal).sum();
    return clinicalResponse("VERIFIED_CLINICAL_NOTIFICATION",items,new Coverage(eligible==mapped?"AVAILABLE":"PARTIAL",eligible,mapped,eligible-mapped),"Notificações clínicas validadas; não equivalem a casos confirmados.");
  }
  private AnimalResponse clinicalNeighborhoods(String competence) {
    String date = competence == null || competence.isBlank() ? null : competence.trim();
    List<MapItem> items = analyticsJdbc.query("SELECT neighborhood_id,COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL' AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND territory_basis IN ('ANIMAL_RESIDENCE_VERIFIED','ANIMAL_EXPOSURE_VERIFIED') AND neighborhood_id IS NOT NULL GROUP BY neighborhood_id ORDER BY neighborhood_id", (rs,row)->new MapItem(rs.getString(1),rs.getLong(2)),date,date);
    long eligible = analyticsJdbc.queryForObject("SELECT COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL' AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND territory_basis IN ('ANIMAL_RESIDENCE_VERIFIED','ANIMAL_EXPOSURE_VERIFIED')",Long.class,date,date);
    long mapped = items.stream().mapToLong(MapItem::notificationsTotal).sum();
    return clinicalResponse("VERIFIED_CLINICAL_NOTIFICATION",items,new Coverage(eligible==mapped?"AVAILABLE":"PARTIAL",eligible,mapped,eligible-mapped),"Notificações clínicas validadas; bairros só aparecem quando a origem os comprovou.");
  }
  private AnimalResponse clinicalResponse(String basis,List<MapItem> items,Coverage coverage,String disclaimer) {
    var publication = analyticsJdbc.queryForObject("SELECT max(batch_id),max(loaded_at) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL'",(rs,row)->new ClinicalPublication(rs.getString(1),rs.getObject(2,OffsetDateTime.class)));
    String fingerprint = publication.batch() == null ? "UNAVAILABLE" : "VET_NOTIFICATION_CLINICAL:" + publication.batch();
    return new AnimalResponse("notifications","ESPORO","VET_NOTIFICATION_CLINICAL",fingerprint,publication.publishedAt(),"VET_NOTIFICATION_CLINICAL_V1",basis,items,coverage,disclaimer);
  }
  private java.util.Map<String,Object> clinicalMetadata() {
    long eligible = analyticsJdbc.queryForObject("SELECT COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL'",Long.class);
    long mapped = analyticsJdbc.queryForObject("SELECT COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL' AND municipality_ibge IS NOT NULL",Long.class);
    List<Integer> years = analyticsJdbc.query("SELECT DISTINCT ano FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL' AND ano IS NOT NULL ORDER BY ano",(rs,row)->rs.getInt(1));
    String batch = analyticsJdbc.queryForObject("SELECT max(batch_id) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL'",String.class);
    String fingerprint = batch == null ? "UNAVAILABLE" : "VET_NOTIFICATION_CLINICAL:" + batch;
    return java.util.Map.of("sourceDataset","VET_NOTIFICATION_CLINICAL","publicationFingerprint",fingerprint,"coverage",java.util.Map.of("status",eligible==0?"UNAVAILABLE":eligible==mapped?"AVAILABLE":"PARTIAL","eligibleRecords",eligible,"mappedRecords",mapped,"unknownTerritoryRecords",eligible-mapped),"availableYears",years,"municipalityOnlyScopes",List.of());
  }
  private byte[] clinicalExport(String competence) {
    String date = competence == null || competence.isBlank() ? null : competence.trim();
    List<MapItem> items = analyticsJdbc.query("SELECT municipality_ibge,COALESCE(sum(cases_total),0) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL' AND (CAST(? AS text) IS NULL OR to_char(make_date(ano,mes,1),'YYYY-MM')=?) AND municipality_ibge IS NOT NULL GROUP BY municipality_ibge ORDER BY municipality_ibge", (rs,row)->new MapItem(rs.getString(1),rs.getLong(2)),date,date);
    String batch = analyticsJdbc.queryForObject("SELECT max(batch_id) FROM analytics_animal.fato_clinical WHERE source_dataset='VET_NOTIFICATION_CLINICAL'",String.class);
    String fingerprint = batch == null ? "UNAVAILABLE" : "VET_NOTIFICATION_CLINICAL:" + batch;
    StringBuilder csv = new StringBuilder("\uFEFFmetric,sourceDataset,publicationFingerprint,territoryCode,notificationsTotal,disclaimer\n");
    for (MapItem item : items) csv.append("notifications,VET_NOTIFICATION_CLINICAL,").append(csvCell(fingerprint)).append(',').append(csvCell(item.territoryCode())).append(',').append(item.notificationsTotal()).append(",Notificações clínicas validadas; não equivalem a casos confirmados.\n");
    return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }
  private String csvCell(String value) { String v=value==null?"":value.trim(); return v.matches("^[=+\\-@].*")?"'"+v:v; }
  private AnimalResponse empty(String source,String basis){return new AnimalResponse("notifications","ESPORO",source,"UNAVAILABLE",null,"ESPORO_HISTORICAL_V1",basis,List.of(),new Coverage("UNAVAILABLE",0,0,0),"Fonte histórica independente; notificações não equivalem a casos confirmados.");}
  public record MapItem(String territoryCode,long notificationsTotal) {}
  public record Coverage(String status,long eligibleRecords,long mappedRecords,long unknownTerritoryRecords) {}
  private record ClinicalPublication(String batch,OffsetDateTime publishedAt) {}
  public record AnimalResponse(String metric,String disease,String sourceDataset,String publicationFingerprint,OffsetDateTime publishedAt,String definitionVersion,String geographicBasis,List<MapItem> items,Coverage coverage,String disclaimer) {}
}
