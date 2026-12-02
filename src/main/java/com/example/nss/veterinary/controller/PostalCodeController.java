package com.example.nss.veterinary.controller;

import com.example.nss.veterinary.dto.response.PostalCodeResponse;
import com.example.nss.veterinary.service.PostalCodeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/addresses/postal-code")
@RequiredArgsConstructor
public class PostalCodeController {
  private final PostalCodeService service;

  @GetMapping("/{postalCode}")
  @PreAuthorize("hasAnyRole('ADMIN','ADMINISTRADOR','CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public PostalCodeResponse lookup(@PathVariable String postalCode, Authentication auth) {
    return service.lookup(postalCode, auth.getName());
  }
}
