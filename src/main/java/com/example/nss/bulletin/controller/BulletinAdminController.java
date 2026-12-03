package com.example.nss.bulletin.controller;

import com.example.nss.bulletin.dto.request.BulletinDecisionRequest;
import com.example.nss.bulletin.dto.request.BulletinUnpublishRequest;
import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.bulletin.service.BulletinAdminService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/bulletins")
@RequiredArgsConstructor
public class BulletinAdminController {
  private final BulletinAdminService service;

  @GetMapping
  @PreAuthorize("hasAnyRole('CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public PublicBulletinPageResponse page(
      @RequestParam(required = false) String disease,
      @RequestParam(required = false) String competence,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.page(disease, competence, page, size);
  }

  @PostMapping("/{bulletinId}/decision")
  @PreAuthorize("hasAnyRole('CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')")
  public PublicBulletinResponse decision(
      @PathVariable UUID bulletinId,
      @RequestHeader("Idempotency-Key") String key,
      @Valid @RequestBody BulletinDecisionRequest input) {
    return service.decision(
        bulletinId, input.decision(), input.reason(), input.expectedVersion(), key);
  }

  @PostMapping("/{bulletinId}/unpublish")
  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public PublicBulletinResponse unpublish(
      @PathVariable UUID bulletinId,
      @RequestHeader("Idempotency-Key") String key,
      @Valid @RequestBody BulletinUnpublishRequest input) {
    return service.unpublish(bulletinId, input.version(), input.reason(), key);
  }
}
