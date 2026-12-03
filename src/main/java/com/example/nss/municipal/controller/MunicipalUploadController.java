package com.example.nss.municipal.controller;

import com.example.nss.municipal.dto.request.UploadContent;
import com.example.nss.municipal.dto.request.UploadValidationRequest;
import com.example.nss.municipal.dto.response.MunicipalUploadPageResponse;
import com.example.nss.municipal.dto.response.MunicipalUploadResponse;
import com.example.nss.municipal.service.MunicipalUploadService;
import jakarta.validation.constraints.AssertTrue;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/municipal/uploads")
@RequiredArgsConstructor
public class MunicipalUploadController {
  private final MunicipalUploadService service;

  @PostMapping(consumes = "multipart/form-data")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','REPRESENTANTE_MUNICIPAL')")
  public MunicipalUploadResponse receive(
      @RequestParam String municipalityIbge,
      @RequestParam String disease,
      @RequestParam String competence,
      @RequestParam MultipartFile file,
      @RequestParam(required = false) UUID supersedesUploadId,
      @RequestParam @AssertTrue boolean sourceDeclaration,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    if (!sourceDeclaration) throw new IllegalArgumentException("sourceDeclaration é obrigatório");
    return service.receive(
        municipalityIbge,
        disease,
        competence,
        new UploadContent(
            file.getOriginalFilename(),
            file.getContentType(),
            file.getSize(),
            file::getInputStream),
        supersedesUploadId,
        idempotencyKey);
  }

  @GetMapping
  @PreAuthorize(
      "hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','REPRESENTANTE_MUNICIPAL')")
  public MunicipalUploadPageResponse page(
      @RequestParam(required = false) String municipalityIbge,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.page(municipalityIbge, page, size);
  }

  @GetMapping("/{uploadId}")
  @PreAuthorize(
      "hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS','REPRESENTANTE_MUNICIPAL')")
  public MunicipalUploadResponse find(@PathVariable UUID uploadId) {
    return service.find(uploadId);
  }

  @PostMapping("/{uploadId}/validation")
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS')")
  public MunicipalUploadResponse validate(
      @PathVariable UUID uploadId,
      @RequestBody @jakarta.validation.Valid UploadValidationRequest input) {
    return service.validate(uploadId, input.decision(), input.reason());
  }

  @GetMapping("/{uploadId}/download")
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL','ANALISTA_DADOS')")
  public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> download(
      @PathVariable UUID uploadId) {
    return org.springframework.http.ResponseEntity.ok()
        .header("Content-Disposition", "attachment")
        .body(service.download(uploadId));
  }
}
