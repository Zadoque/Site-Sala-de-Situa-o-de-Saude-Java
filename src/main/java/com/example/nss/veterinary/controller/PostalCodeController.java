package com.example.nss.veterinary.controller;

import com.example.nss.veterinary.service.PostalCodeService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/v1/addresses/postal-code")
@RequiredArgsConstructor
public class PostalCodeController {
  private final PostalCodeService service;
  @GetMapping("/{postalCode}")
  @PreAuthorize("hasAnyRole('CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public Map<String,Object> lookup(@PathVariable String postalCode, Authentication auth) { return service.lookup(postalCode, auth.getName()); }
}
