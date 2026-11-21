package com.example.nss.user.controller;

import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.response.MeResponse;
import com.example.nss.user.dto.response.UserResponse;
import com.example.nss.user.service.UserService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** RFC v1.5 identity route; the existing /auth/me route remains backward compatible. */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserIdentityController {
  private final UserService userService;
  private final UserMapper userMapper;

  @GetMapping("/me")
  public ResponseEntity<MeResponse> me(Authentication authentication) {
    UserResponse user = userMapper.toResponse(userService.getByEmail(authentication.getName()));
    var permissions = new java.util.ArrayList<String>();
    if (authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
      permissions.add("USER_MANAGEMENT");
    }
    if (authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_REPRESENTANTE_MUNICIPAL".equals(a.getAuthority()))) {
      permissions.add("MUNICIPAL_UPLOAD");
    }
    authentication.getAuthorities().stream().map(a -> a.getAuthority())
        .filter(a -> a.startsWith("PERM_")).map(a -> a.substring("PERM_".length()))
        .forEach(permissions::add);
    return ResponseEntity.ok(
        new MeResponse(user.email(), user.nome(), user.ativo(), permissions));
  }
}
