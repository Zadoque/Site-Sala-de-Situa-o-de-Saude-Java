package com.example.nss.bulletin.controller;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.bulletin.service.PublicBulletinService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/bulletins")
@RequiredArgsConstructor
public class PublicBulletinController {
  private final PublicBulletinService service;

  @PreAuthorize("permitAll()")
  @GetMapping
  public ResponseEntity<PublicBulletinPageResponse> page(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.page(page, size));
  }

  @PreAuthorize("permitAll()")
  @GetMapping("/{bulletinId}")
  public ResponseEntity<PublicBulletinResponse> byId(@PathVariable UUID bulletinId) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.byId(bulletinId));
  }

  @PreAuthorize("permitAll()")
  @GetMapping(value = "/{bulletinId}/html", produces = MediaType.TEXT_HTML_VALUE)
  public ResponseEntity<String> html(@PathVariable UUID bulletinId) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.html(bulletinId));
  }

  @PreAuthorize("permitAll()")
  @GetMapping(value = "/{bulletinId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
  public ResponseEntity<byte[]> pdf(@PathVariable UUID bulletinId) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .header("Content-Disposition", "inline; filename=boletim-" + bulletinId + ".pdf")
        .body(service.pdf(bulletinId));
  }
}
