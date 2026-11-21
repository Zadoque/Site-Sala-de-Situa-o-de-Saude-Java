package com.example.nss.institutional.controller;

import com.example.nss.institutional.service.BrandService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/brand")
@RequiredArgsConstructor
public class PublicBrandController {
  private final BrandService service;

  @GetMapping
  public Map<String, Object> get() {
    return service.published();
  }
}
