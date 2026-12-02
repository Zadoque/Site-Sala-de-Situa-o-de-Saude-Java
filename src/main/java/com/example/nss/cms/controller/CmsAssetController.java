package com.example.nss.cms.controller;

import com.example.nss.cms.dto.response.AssetResponse;
import com.example.nss.cms.service.CmsAssetService;
import com.example.nss.shared.exception.ServiceFailure;
import java.io.IOException;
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

@PreAuthorize("denyAll()")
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
    try {
      return service.upload(file.getBytes(), altText, license, credit, auth.getName());
    } catch (IOException e) {
      throw new ServiceFailure(
          ServiceFailure.Kind.CONTENT_INVALID, "não foi possível ler a imagem", e);
    }
  }
}
