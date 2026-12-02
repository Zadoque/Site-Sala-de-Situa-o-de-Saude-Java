package com.example.nss.cms.controller;

import com.example.nss.cms.dto.response.PublicPostPageResponse;
import com.example.nss.cms.dto.response.PublicPostResponse;
import com.example.nss.cms.service.PublicPostService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/posts")
@RequiredArgsConstructor
public class PublicPostController {
  private final PublicPostService service;

  @PreAuthorize("permitAll()")
  @GetMapping
  public ResponseEntity<PublicPostPageResponse> page(
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(service.page(q, page, size));
  }

  @PreAuthorize("permitAll()")
  @GetMapping("/{slug}")
  public ResponseEntity<PublicPostResponse> bySlug(@PathVariable String slug) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.bySlug(slug));
  }
}
