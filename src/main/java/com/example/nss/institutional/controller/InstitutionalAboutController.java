package com.example.nss.institutional.controller;

import com.example.nss.institutional.service.AboutService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/institutional/about")
@RequiredArgsConstructor
public class InstitutionalAboutController {
  private final AboutService service;

  @PutMapping
  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public JsonNode publish(@RequestHeader("If-Match") String etag, @RequestBody JsonNode content, Authentication auth) {
    return service.publish(content, parseVersion(etag), auth.getName());
  }

  private long parseVersion(String etag) {
    try { return Long.parseLong(etag.replace("\"", "")); }
    catch (RuntimeException e) { throw new IllegalArgumentException("If-Match inválido"); }
  }
}
