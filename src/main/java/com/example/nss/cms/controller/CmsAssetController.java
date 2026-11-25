package com.example.nss.cms.controller;

import com.example.nss.cms.dto.response.AssetResponse;
import com.example.nss.cms.service.CmsAssetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/media")
@RequiredArgsConstructor
public class CmsAssetController {
  private final CmsAssetService service;

  @PostMapping(consumes = "multipart/form-data")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('ADMIN','ESCRITOR','ESCRITOR_CHEFE')")
  public AssetResponse upload(
      @RequestParam MultipartFile file,
      @RequestParam(required = false) String altText,
      @RequestParam(required = false) String license,
      @RequestParam(required = false) String credit,
      Authentication auth) {
    return service.upload(file, altText, license, credit, auth.getName());
  }
}
