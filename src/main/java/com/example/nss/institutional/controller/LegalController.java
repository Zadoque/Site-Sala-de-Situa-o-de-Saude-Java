package com.example.nss.institutional.controller;

import com.example.nss.institutional.dto.request.LegalRequest;
import com.example.nss.institutional.dto.response.LegalPublishedResponse;
import com.example.nss.institutional.dto.response.LegalResponse;
import com.example.nss.institutional.service.LegalService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class LegalController {
  private final LegalService service;

  @GetMapping("/api/public/legal/{documentSlug}")
  public LegalResponse get(@PathVariable String documentSlug) {
    return service.get(documentSlug);
  }

  @PutMapping("/api/v1/institutional/legal/{documentSlug}")
  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public LegalPublishedResponse publish(
      @PathVariable String documentSlug, @RequestBody LegalRequest input, Authentication auth) {
    return service.publish(documentSlug, input.html(), input.legalApprovalId(), auth.getName());
  }
}
