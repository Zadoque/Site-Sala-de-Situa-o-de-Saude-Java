package com.example.nss.institutional.controller;

import com.example.nss.institutional.service.AboutService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/about")
@RequiredArgsConstructor
public class PublicAboutController {
  private final AboutService service;

  @PreAuthorize("permitAll()")
  @GetMapping
  public JsonNode get() {
    return service.published();
  }
}
