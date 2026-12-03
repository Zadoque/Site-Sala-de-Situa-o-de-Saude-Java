package com.example.nss.institutional.controller;

import com.example.nss.institutional.service.BrandService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/brand/assets")
@RequiredArgsConstructor
public class PublicBrandAssetController {
  private final BrandService service;

  @PreAuthorize("permitAll()")
  @GetMapping("/{assetId}")
  public ResponseEntity<Resource> get(@PathVariable UUID assetId) {
    var asset = service.resource(assetId);
    MediaType type =
        asset.contentType() == null
            ? MediaType.APPLICATION_OCTET_STREAM
            : MediaType.parseMediaType(asset.contentType());
    return ResponseEntity.ok().contentType(type).body(asset.resource());
  }
}
