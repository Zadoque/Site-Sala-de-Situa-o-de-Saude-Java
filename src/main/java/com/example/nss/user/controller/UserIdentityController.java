package com.example.nss.user.controller;

import com.example.nss.user.dto.mapper.AuthMapper;
import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.response.MeResponse;
import com.example.nss.user.dto.response.UserResponse;
import com.example.nss.user.service.AuthApplicationService;
import com.example.nss.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** RFC identity route for the authenticated user's current account view. */
@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserIdentityController {
  private final UserService userService;
  private final UserMapper userMapper;
  private final AuthMapper authMapper;
  private final AuthApplicationService authApplicationService;

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/me")
  public ResponseEntity<MeResponse> me(Authentication authentication) {
    UserResponse user = userMapper.toResponse(userService.getByEmail(authentication.getName()));
    var permissions = authApplicationService.permissions(authentication.getAuthorities());
    return ResponseEntity.ok(authMapper.toMeResponse(user, permissions));
  }
}
