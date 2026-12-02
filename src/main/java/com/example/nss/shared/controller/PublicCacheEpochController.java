package com.example.nss.shared.controller;

import com.example.nss.shared.dto.mapper.CacheEpochMapper;
import com.example.nss.shared.dto.response.CacheEpochResponse;
import com.example.nss.shared.service.CacheEpochService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/cache/epochs")
@RequiredArgsConstructor
public class PublicCacheEpochController {
  private final CacheEpochService service;
  private final CacheEpochMapper mapper;

  @PreAuthorize("permitAll()")
  @GetMapping
  public CacheEpochResponse get() {
    return mapper.toResponse(service.current());
  }
}
