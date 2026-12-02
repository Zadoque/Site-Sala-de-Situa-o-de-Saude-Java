package com.example.nss.cms.controller;

import com.example.nss.cms.dto.request.AssetReferenceRequest;
import com.example.nss.cms.service.CmsAssetReferenceService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/media")
@RequiredArgsConstructor
public class CmsAssetReferenceController {
  private final CmsAssetReferenceService service;

  @PostMapping("/{assetId}/references/{revisionId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAnyRole('ADMIN','ESCRITOR','ESCRITOR_CHEFE')")
  public void attach(
      @PathVariable UUID assetId,
      @PathVariable UUID revisionId,
      @RequestBody AssetReferenceRequest input,
      Authentication auth) {
    boolean chief =
        auth.getAuthorities().stream()
            .anyMatch(
                a ->
                    a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_ESCRITOR_CHEFE"));
    service.attach(
        assetId,
        revisionId,
        input.altText(),
        input.caption(),
        input.credit(),
        auth.getName(),
        chief);
  }
}
