package com.example.nss.shared.controller;

import com.example.nss.shared.service.CacheEpochService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/cache/epochs")
@RequiredArgsConstructor
public class PublicCacheEpochController {
  private final CacheEpochService service;
  @GetMapping public Map<String,Long> get() { return service.current(); }
}
