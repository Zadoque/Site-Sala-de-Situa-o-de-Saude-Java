package com.example.nss.institutional.controller;

import com.example.nss.institutional.dto.response.BrandResponse;
import com.example.nss.institutional.service.BrandService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/brand")
@RequiredArgsConstructor
public class PublicBrandController {
  private final BrandService service;

  @PreAuthorize("permitAll()")
  @GetMapping
  public BrandResponse get() {
    return service.published();
  }
}
