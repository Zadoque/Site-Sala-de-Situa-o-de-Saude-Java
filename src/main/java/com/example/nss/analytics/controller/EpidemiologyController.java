package com.example.nss.analytics.controller;

import com.example.nss.analytics.dto.mapper.AnalyticsMapper;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.dto.response.MetadataResponse;
import com.example.nss.analytics.entity.EpidemiologyFilter;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.service.EpidemiologyService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import com.example.nss.shared.service.GrantScopeAuthorization;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EpidemiologyController {
  private final EpidemiologyService service;
  private final AnalyticsMapper mapper;
  private final GrantScopeAuthorization grantScope;

  @GetMapping("/epidemiology/region") @PreAuthorize("hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS')")
  public AnalyticsResponse region(@ModelAttribute FilterRequest request, Authentication authentication) {
    grantScope.requireHuman(authentication, request.toFilter());
    return mapper.toResponse(service.query(Geography.REGION, request.toFilter()));
  }

  @GetMapping("/epidemiology/state") @PreAuthorize("hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS')")
  public AnalyticsResponse state(@ModelAttribute FilterRequest request, Authentication authentication) {
    grantScope.requireHuman(authentication, request.toFilter());
    return mapper.toResponse(service.query(Geography.STATE, request.toFilter()));
  }

  @GetMapping("/epidemiology/municipalities") @PreAuthorize("hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS')")
  public AnalyticsResponse municipalities(@ModelAttribute FilterRequest request, Authentication authentication) {
    grantScope.requireHuman(authentication, request.toFilter());
    return mapper.toResponse(service.query(Geography.MUNICIPALITY, request.toFilter()));
  }

  @GetMapping("/epidemiology/districts") @PreAuthorize("hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS')")
  public AnalyticsResponse districts(@ModelAttribute FilterRequest request, Authentication authentication) {
    grantScope.requireHuman(authentication, request.toFilter());
    return mapper.toResponse(service.query(Geography.DISTRICT, request.toFilter()));
  }

  @GetMapping("/epidemiology/neighborhoods") @PreAuthorize("hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS')")
  public AnalyticsResponse neighborhoods(@ModelAttribute FilterRequest request, Authentication authentication) {
    grantScope.requireHuman(authentication, request.toFilter());
    return mapper.toResponse(service.query(Geography.NEIGHBORHOOD, request.toFilter()));
  }

  @GetMapping("/diseases") @PreAuthorize("hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS')")
  public DiseaseListResponse diseases() {
    return new DiseaseListResponse(service.diseases());
  }

  @GetMapping({"/metadata", "/epidemiology/metadata"}) @PreAuthorize("hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','CHEFE_GERAL','ANALISTA_DADOS')")
  public MetadataResponse metadata() {
    return mapper.toResponse(service.metadata());
  }

  @GetMapping("/epidemiology/export")
  @PreAuthorize("hasAuthority('PERM_map.human.view') or hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS')")
  public ResponseEntity<byte[]> export(@RequestParam String disease, @RequestParam Integer year,
      @RequestParam Integer month, @RequestParam String geography, Authentication authentication) {
    Geography level;
    try { level = Geography.valueOf(geography.trim().toUpperCase(java.util.Locale.ROOT)); }
    catch (RuntimeException e) { throw new IllegalArgumentException("geography inválida"); }
    EpidemiologyFilter filter = new EpidemiologyFilter(disease,year,month,null,null,null,null,null,null);
    grantScope.requireHuman(authentication, filter);
    AnalyticsResponse response = mapper.toResponse(service.query(level, filter));
    StringBuilder csv = new StringBuilder("\uFEFFmetric,sourceDataset,publicationFingerprint,territoryCode,name,notificationsTotal,disclaimer\n");
    for (AnalyticsResponse.TerritoryItem item : response.items()) csv.append("notifications,ANALYTICS_GOLD,"
        ).append(csvCell(response.sourceExtractedAt()==null?"UNAVAILABLE":response.sourceExtractedAt().toString())).append(',')
        .append(csvCell(item.code())).append(',').append(csvCell(item.name())).append(',').append(item.notificationsTotal())
        .append(",Notificações não equivalem a casos confirmados.\n");
    return ResponseEntity.ok().header("Content-Type","text/csv; charset=UTF-8").header("Content-Disposition","attachment; filename=epidemiology.csv").body(csv.toString().getBytes(StandardCharsets.UTF_8));
  }

  private String csvCell(String value) { String v=value==null?"":value.trim(); return v.matches("^[=+\\-@].*")?"'"+v:v; }

  public record FilterRequest(
      String disease,
      Integer year,
      Integer month,
      String sex,
      String ageBand,
      String municipalityCode,
      String districtCode,
      String ufCode,
      String regionCode) {
    public FilterRequest(
        String disease,
        Integer year,
        Integer month,
        String sex,
        String ageBand,
        String municipalityCode,
        String districtCode) {
      this(disease, year, month, sex, ageBand, municipalityCode, districtCode, null, null);
    }

    EpidemiologyFilter toFilter() {
      return new EpidemiologyFilter(
          disease, year, month, sex, ageBand, municipalityCode, districtCode, ufCode, regionCode);
    }
  }

  public record DiseaseListResponse(List<String> items) {}
}
