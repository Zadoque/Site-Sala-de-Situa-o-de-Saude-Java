package com.example.nss.audit.controller;

import com.example.nss.audit.dto.response.AuditEventPageResponse;
import com.example.nss.audit.dto.request.AuditEventsRequest;
import com.example.nss.audit.service.AuditQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit/events")
@RequiredArgsConstructor
public class AuditController {
  private final AuditQueryService service;

  @GetMapping
  @PreAuthorize("hasAnyRole('ADMIN','CHEFE_GERAL')")
  public AuditEventPageResponse page(
      @RequestParam(required = false) Long actorId,
      @RequestParam(required = false) String action,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      Authentication auth) {
    boolean chief =
        auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CHEFE_GERAL"));
    return service.page(new AuditEventsRequest(actorId, action, page, size), auth.getName(), chief);
  }
}
