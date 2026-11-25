package com.example.nss.user.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.request.RoleChangeRequest;
import com.example.nss.user.entity.User;
import com.example.nss.user.entity.UserAuthorizationSummary;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.service.IdentityAuthorizationService;
import com.example.nss.user.service.UserService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.security.core.Authentication;

class IdentityAuthorizationControllerTest {
  @Test
  void mapsRoleMutationToHttpSummary() {
    IdentityAuthorizationService service = mock(IdentityAuthorizationService.class);
    UserService users = mock(UserService.class);
    JwtService jwt = mock(JwtService.class);
    Authentication authentication = mock(Authentication.class);
    User actor = new User();
    actor.setId(7L);
    actor.setAccountVersion(0L);
    when(authentication.getName()).thenReturn("admin@nss.test");
    when(users.entityByEmail("admin@nss.test")).thenReturn(actor);
    when(jwt.isStepUpProofValid("proof", actor)).thenReturn(true);
    when(service.assignRole(
            42L, 7L, "ANALISTA_DADOS", "motivo", "9d4fbe1c-7e31-45b0-90d5-b8f4f0f0a2aa"))
        .thenReturn(
            new UserAuthorizationSummary(
                42L,
                "Ana",
                "ana@nss.test",
                List.of("ANALISTA_DADOS"),
                List.of(),
                3L,
                true,
                List.of()));

    var result =
        new IdentityAuthorizationController(
                service, users, jwt, Mappers.getMapper(UserMapper.class))
            .role(
                42L,
                "9d4fbe1c-7e31-45b0-90d5-b8f4f0f0a2aa",
                new RoleChangeRequest("ANALISTA_DADOS", "motivo", "proof"),
                authentication);

    assertEquals(42L, result.id());
    assertEquals(List.of("ANALISTA_DADOS"), result.roles());
  }
}
