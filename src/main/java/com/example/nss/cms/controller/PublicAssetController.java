package com.example.nss.cms.controller;

import com.example.nss.cms.service.PublicAssetService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/media")
@RequiredArgsConstructor
public class PublicAssetController {
  private final PublicAssetService service;

  @PreAuthorize("permitAll()")
  @GetMapping("/{assetId}")
  public ResponseEntity<Resource> get(@PathVariable UUID assetId) {
    var asset = service.resource(assetId);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.parseMediaType(asset.contentType()))
        .body(asset.resource());
  }
}
