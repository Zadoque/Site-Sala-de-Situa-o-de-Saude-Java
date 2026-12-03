package com.example.nss.user.controller;

import com.example.nss.user.dto.response.MeResponse;
import com.example.nss.user.service.AuthApplicationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** RFC identity route for the authenticated user's current account view. */
@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserIdentityController {
  private final AuthApplicationService authApplicationService;

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/me")
  public ResponseEntity<MeResponse> me() {
    return ResponseEntity.ok(authApplicationService.currentUser());
  }
}
