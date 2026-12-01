package com.example.nss.analytics.controller;

import com.example.nss.analytics.dto.mapper.AnalyticsMapper;
import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.dto.response.DiseaseListResponse;
import com.example.nss.analytics.dto.response.MetadataResponse;
import com.example.nss.analytics.entity.EpidemiologyFilter;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.service.EpidemiologyService;
import com.example.nss.analytics.security.HumanAnalyticsAuthorization;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EpidemiologyController {
  private final EpidemiologyService service;
  private final AnalyticsMapper mapper;
  private final HumanAnalyticsAuthorization grantScope;

  @GetMapping("/epidemiology/region")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse region(
      @ModelAttribute EpidemiologyFilterRequest request, Authentication authentication) {
    var filter = mapper.toFilter(request);
    grantScope.requireHuman(authentication, filter);
    return mapper.toResponse(service.query(Geography.REGION, filter));
  }

  @GetMapping("/epidemiology/state")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse state(
      @ModelAttribute EpidemiologyFilterRequest request, Authentication authentication) {
    var filter = mapper.toFilter(request);
    grantScope.requireHuman(authentication, filter);
    return mapper.toResponse(service.query(Geography.STATE, filter));
  }

  @GetMapping("/epidemiology/municipalities")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse municipalities(
      @ModelAttribute EpidemiologyFilterRequest request, Authentication authentication) {
    var filter = mapper.toFilter(request);
    grantScope.requireHuman(authentication, filter);
    return mapper.toResponse(service.query(Geography.MUNICIPALITY, filter));
  }

  @GetMapping("/epidemiology/districts")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse districts(
      @ModelAttribute EpidemiologyFilterRequest request, Authentication authentication) {
    var filter = mapper.toFilter(request);
    grantScope.requireHuman(authentication, filter);
    return mapper.toResponse(service.query(Geography.DISTRICT, filter));
  }

  @GetMapping("/epidemiology/neighborhoods")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse neighborhoods(
      @ModelAttribute EpidemiologyFilterRequest request, Authentication authentication) {
    var filter = mapper.toFilter(request);
    grantScope.requireHuman(authentication, filter);
    return mapper.toResponse(service.query(Geography.NEIGHBORHOOD, filter));
  }

  @GetMapping("/diseases")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public DiseaseListResponse diseases() {
    return mapper.toDiseaseListResponse(service.diseases());
  }

  @GetMapping("/epidemiology/metadata")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public MetadataResponse metadata() {
    return mapper.toResponse(service.metadata());
  }

  @GetMapping("/epidemiology/export")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public ResponseEntity<byte[]> export(
      @RequestParam String disease,
      @RequestParam Integer year,
      @RequestParam Integer month,
      @RequestParam String geography,
      Authentication authentication) {
    Geography level;
    try {
      level = Geography.valueOf(geography.trim().toUpperCase(java.util.Locale.ROOT));
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("geography inválida", e);
    }
    EpidemiologyFilter filter =
        new EpidemiologyFilter(disease, year, month, null, null, null, null, null, null);
    grantScope.requireHuman(authentication, filter);
    AnalyticsResponse response = mapper.toResponse(service.query(level, filter));
    StringBuilder csv =
        new StringBuilder(
            "\uFEFFmetric,sourceDataset,publicationFingerprint,territoryCode,name,notificationsTotal,disclaimer\n");
    for (AnalyticsResponse.TerritoryItem item : response.items())
      csv.append("notifications,ANALYTICS_GOLD,")
          .append(
              csvCell(
                  response.sourceExtractedAt() == null
                      ? "UNAVAILABLE"
                      : response.sourceExtractedAt().toString()))
          .append(',')
          .append(csvCell(item.code()))
          .append(',')
          .append(csvCell(item.name()))
          .append(',')
          .append(item.notificationsTotal())
          .append(",Notificações não equivalem a casos confirmados.\n");
    return ResponseEntity.ok()
        .header("Content-Type", "text/csv; charset=UTF-8")
        .header("Content-Disposition", "attachment; filename=epidemiology.csv")
        .body(csv.toString().getBytes(StandardCharsets.UTF_8));
  }

  private String csvCell(String value) {
    String v = value == null ? "" : value.trim();
    return v.matches("^[=+\\-@].*") ? "'" + v : v;
  }
}
