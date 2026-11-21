package com.example.nss.veterinary.controller;

import com.example.nss.veterinary.service.AnimalEpidemiologyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import com.example.nss.shared.service.GrantScopeAuthorization;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/animal/epidemiology")
@RequiredArgsConstructor
public class AnimalEpidemiologyController {
  private final AnimalEpidemiologyService service;
  private final GrantScopeAuthorization grantScope;
  @GetMapping("/summary") @PreAuthorize("hasAuthority('PERM_map.animal.view') or hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public AnimalEpidemiologyService.AnimalResponse summary(@RequestParam String sourceDataset,@RequestParam(required=false) String competence,@RequestParam(required=false) Integer speciesCode, Authentication authentication){grantScope.requireAnimal(authentication);return service.summary(sourceDataset,competence,speciesCode);}
  @GetMapping("/neighborhoods") @PreAuthorize("hasAuthority('PERM_map.animal.view') or hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public AnimalEpidemiologyService.AnimalResponse neighborhoods(@RequestParam String sourceDataset,@RequestParam(required=false) String competence, Authentication authentication){grantScope.requireAnimal(authentication);return service.neighborhoods(sourceDataset,competence);}
  @GetMapping("/metadata") @PreAuthorize("hasAuthority('PERM_map.animal.view') or hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public java.util.Map<String,Object> metadata(@RequestParam String sourceDataset, Authentication authentication){grantScope.requireAnimal(authentication);return service.metadata(sourceDataset);}
  @GetMapping("/export") @PreAuthorize("hasAuthority('PERM_map.animal.view') or hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public org.springframework.http.ResponseEntity<byte[]> export(@RequestParam String sourceDataset,@RequestParam(required=false) String competence, Authentication authentication){grantScope.requireAnimal(authentication);return org.springframework.http.ResponseEntity.ok().header("Content-Type","text/csv; charset=UTF-8").header("Content-Disposition","attachment; filename=animal-epidemiology.csv").body(service.export(sourceDataset,competence));}
}
