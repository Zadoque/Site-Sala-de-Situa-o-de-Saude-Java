package com.example.nss.cms.controller;

import com.example.nss.cms.dto.response.PublicSearchResponse;
import com.example.nss.cms.service.PublicSearchService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/search")
@RequiredArgsConstructor
public class PublicSearchController {
  private final PublicSearchService service;

  @PreAuthorize("permitAll()")
  @GetMapping
  public PublicSearchResponse search(
      @RequestParam String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "all") String type,
      @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    return service.search(q, page, size, type, from, to);
  }
}
