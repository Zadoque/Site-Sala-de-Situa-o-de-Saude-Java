package com.example.nss.veterinary.controller;

import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.veterinary.dto.response.AnimalEpidemiologyResponse;
import com.example.nss.veterinary.dto.response.AnimalMetadataResponse;
import com.example.nss.veterinary.service.AnimalEpidemiologyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/animal/epidemiology")
@RequiredArgsConstructor
public class AnimalEpidemiologyController {
  private final AnimalEpidemiologyService service;
  private final AuthRateLimiter rateLimiter;

  private void limitPublic(Authentication authentication) {
    if (authentication instanceof AnonymousAuthenticationToken)
      rateLimiter.registerPublicAnalyticsAttempt();
  }

  @GetMapping("/summary")
  @PreAuthorize(
      "hasAuthority('PERM_map.animal.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','ANALISTA_DADOS','ESCRITOR_CHEFE')")
  public AnimalEpidemiologyResponse summary(
      @RequestParam String sourceDataset,
      @RequestParam(required = false) String competence,
      @RequestParam(required = false) Integer speciesCode,
      Authentication authentication) {
    limitPublic(authentication);
    return service.summary(sourceDataset, competence, speciesCode);
  }

  @GetMapping("/municipalities")
  @PreAuthorize(
      "@animalAnalyticsAuthorization.isPublicOrAllowed(authentication) or hasAuthority('PERM_map.animal.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','ANALISTA_DADOS','ESCRITOR_CHEFE')")
  public AnimalEpidemiologyResponse municipalities(
      @RequestParam String sourceDataset,
      @RequestParam(required = false) String competence,
      @RequestParam(required = false) Integer speciesCode,
      Authentication authentication) {
    limitPublic(authentication);
    return service.summary(sourceDataset, competence, speciesCode);
  }

  @GetMapping("/metadata")
  @PreAuthorize(
      "@animalAnalyticsAuthorization.isPublicOrAllowed(authentication) or hasAuthority('PERM_map.animal.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','ANALISTA_DADOS','ESCRITOR_CHEFE')")
  public AnimalMetadataResponse metadata(
      @RequestParam String sourceDataset, Authentication authentication) {
    limitPublic(authentication);
    return service.metadata(sourceDataset);
  }

  @GetMapping("/export")
  @PreAuthorize(
      "hasAuthority('PERM_map.animal.view') or hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO','ANALISTA_DADOS','ESCRITOR_CHEFE')")
  public org.springframework.http.ResponseEntity<byte[]> export(
      @RequestParam String sourceDataset,
      @RequestParam(required = false) String competence,
      @RequestParam(required = false) Integer speciesCode,
      @RequestHeader("If-Match") String fingerprint) {
    return org.springframework.http.ResponseEntity.ok()
        .header("Content-Type", "text/csv; charset=UTF-8")
        .header("Content-Disposition", "attachment; filename=animal-epidemiology.csv")
        .body(service.export(sourceDataset, competence, speciesCode, fingerprint));
  }
}
