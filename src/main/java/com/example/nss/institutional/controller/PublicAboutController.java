package com.example.nss.institutional.controller;

import com.example.nss.institutional.service.AboutService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/public/about")
@RequiredArgsConstructor
public class PublicAboutController {
  private final AboutService service;

  @GetMapping
  public JsonNode get() {
    return service.published();
  }
}
