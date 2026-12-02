package com.example.nss.audit.controller;

import com.example.nss.audit.dto.response.AuditEventPageResponse;
import com.example.nss.audit.dto.request.MyActivityRequest;
import com.example.nss.audit.service.AuditQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/me/activity")
@RequiredArgsConstructor
public class MyActivityController {
  private final AuditQueryService service;

  @GetMapping
  @PreAuthorize("isAuthenticated()")
  public AuditEventPageResponse page(
      @RequestParam(required = false) String action,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      Authentication auth) {
    return service.page(new MyActivityRequest(action, page, size), auth);
  }
}
