package com.example.nss.user.controller;

import com.example.nss.user.dto.mapper.AuthMapper;
import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.response.MeResponse;
import com.example.nss.user.dto.response.UserResponse;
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

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/me")
  public ResponseEntity<MeResponse> me(Authentication authentication) {
    UserResponse user = userMapper.toResponse(userService.getByEmail(authentication.getName()));
    var permissions = new java.util.ArrayList<String>();
    if (authentication.getAuthorities().stream()
        .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
      permissions.add("USER_MANAGEMENT");
    }
    if (authentication.getAuthorities().stream()
        .anyMatch(
            a ->
                "ROLE_ADMIN".equals(a.getAuthority())
                    || "ROLE_REPRESENTANTE_MUNICIPAL".equals(a.getAuthority()))) {
      permissions.add("MUNICIPAL_UPLOAD");
    }
    if (authentication.getAuthorities().stream().anyMatch(this::hasAutomaticMapAccess)) {
      permissions.add("map.human.view");
      permissions.add("map.animal.view");
    }
    authentication.getAuthorities().stream()
        .map(a -> a.getAuthority())
        .filter(a -> a.startsWith("PERM_"))
        .map(a -> a.substring("PERM_".length()))
        .forEach(permissions::add);
    return ResponseEntity.ok(authMapper.toMeResponse(user, permissions));
  }

  private boolean hasAutomaticMapAccess(
      org.springframework.security.core.GrantedAuthority authority) {
    return java.util.Set.of(
            "ROLE_ADMIN",
            "ROLE_CHEFE_GERAL",
            "ROLE_ADMINISTRADOR",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_ANALISTA_DADOS",
            "ROLE_ESCRITOR_CHEFE")
        .contains(authority.getAuthority());
  }
}
