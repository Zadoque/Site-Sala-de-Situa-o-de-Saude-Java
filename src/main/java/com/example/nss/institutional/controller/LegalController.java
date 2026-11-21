package com.example.nss.institutional.controller;

import com.example.nss.institutional.service.LegalService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class LegalController {
  private final LegalService service;
  @GetMapping("/api/public/legal/{documentSlug}")
  public Map<String, Object> get(@PathVariable String documentSlug) { return service.get(documentSlug); }
  @PutMapping("/api/v1/institutional/legal/{documentSlug}")
  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public Map<String, Object> publish(@PathVariable String documentSlug, @RequestBody LegalInput input, Authentication auth) {
    return service.publish(documentSlug, input.html(), input.legalApprovalId(), auth.getName());
  }
  public record LegalInput(String html, String legalApprovalId, String reason) {}
}
