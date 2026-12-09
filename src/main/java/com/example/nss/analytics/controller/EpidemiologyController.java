package com.example.nss.analytics.controller;

import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.dto.response.DiseaseListResponse;
import com.example.nss.analytics.dto.response.MetadataResponse;
import com.example.nss.analytics.service.EpidemiologyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EpidemiologyController {
  private final EpidemiologyService service;

  @GetMapping("/epidemiology/region")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse region(@ModelAttribute EpidemiologyFilterRequest request) {
    return service.query("REGION", request);
  }

  @GetMapping("/epidemiology/state")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse state(@ModelAttribute EpidemiologyFilterRequest request) {
    return service.query("STATE", request);
  }

  @GetMapping("/epidemiology/municipalities")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse municipalities(@ModelAttribute EpidemiologyFilterRequest request) {
    return service.query("MUNICIPALITY", request);
  }

  @GetMapping("/epidemiology/districts")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse districts(@ModelAttribute EpidemiologyFilterRequest request) {
    return service.query("DISTRICT", request);
  }

  @GetMapping("/epidemiology/neighborhoods")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public AnalyticsResponse neighborhoods(@ModelAttribute EpidemiologyFilterRequest request) {
    return service.query("NEIGHBORHOOD", request);
  }

  @GetMapping("/diseases")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public DiseaseListResponse diseases() {
    return service.diseaseResponse();
  }

  @GetMapping("/epidemiology/metadata")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public MetadataResponse metadata() {
    return service.metadata();
  }

  @GetMapping("/epidemiology/export")
  @PreAuthorize(
      "hasAuthority('PERM_map.human.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','AGENTE_EPIDEMIOLOGICO','ESCRITOR_CHEFE')")
  public ResponseEntity<byte[]> export(
      @RequestParam String geography,
      @ModelAttribute EpidemiologyFilterRequest request,
      @RequestHeader("If-Match") String fingerprint) {
    return ResponseEntity.ok()
        .header("Content-Type", "text/csv; charset=UTF-8")
        .header("Content-Disposition", "attachment; filename=epidemiology.csv")
        .body(service.export(geography, request, fingerprint));
  }
}
