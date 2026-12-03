package com.example.nss.institutional.controller;

import com.example.nss.institutional.dto.response.TeamResponse;
import com.example.nss.institutional.service.InstitutionalTeamService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/team")
@RequiredArgsConstructor
public class PublicTeamController {
  private final InstitutionalTeamService service;

  @GetMapping
  @PreAuthorize("permitAll()")
  public TeamResponse get() {
    return service.publicTeam();
  }
}
