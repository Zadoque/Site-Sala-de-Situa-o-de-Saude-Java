package com.example.nss.institutional.controller;

import com.example.nss.institutional.dto.request.TeamRequest;
import com.example.nss.institutional.dto.response.TeamResponse;
import com.example.nss.institutional.service.InstitutionalTeamService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/institutional/team")
@RequiredArgsConstructor
public class InstitutionalTeamController {
  private final InstitutionalTeamService service;

  @GetMapping
  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public TeamResponse get() {
    return service.administrativeTeam();
  }

  @PutMapping
  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public TeamResponse publish(
      @RequestHeader("If-Match") String etag, @Valid @RequestBody TeamRequest request) {
    return service.publish(request, parseVersion(etag));
  }

  private long parseVersion(String etag) {
    try {
      String value = etag.trim();
      if (value.startsWith("W/")) throw new IllegalArgumentException();
      if (value.startsWith("\"") && value.endsWith("\""))
        value = value.substring(1, value.length() - 1);
      return Long.parseLong(value);
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("If-Match inválido", e);
    }
  }
}
