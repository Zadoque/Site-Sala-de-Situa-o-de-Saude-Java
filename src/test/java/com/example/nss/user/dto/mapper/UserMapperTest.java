package com.example.nss.user.dto.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.UserRepository.GrantDetail;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class UserMapperTest {

  private final UserMapper mapper = Mappers.getMapper(UserMapper.class);

  @Test
  void mapsUserToPublicResponse() {
    User user = user();

    var response = mapper.toResponse(user);

    assertEquals(user.getId(), response.id());
    assertEquals(user.getNome(), response.nome());
    assertEquals(user.getEmail(), response.email());
    assertTrue(response.ativo());
  }

  @Test
  void mapsUserToManagedResponse() {
    User user = user();

    var response =
        mapper.toManagedResponse(
            user,
            true,
            List.of("ADMIN"),
            List.of("map.human.view"),
            List.of(grant("map.human.view", "STATE", "RJ")));

    assertEquals(user.getId(), response.id());
    assertEquals(user.getNome(), response.name());
    assertEquals(user.getAccountType(), response.accountType());
    assertTrue(response.active());
    assertTrue(response.firstAccessPending());
    assertEquals(List.of("ADMIN"), response.roles());
    assertEquals(List.of("map.human.view"), response.permissions());
    assertEquals("RJ", response.grants().getFirst().clinicId());
  }

  private GrantDetail grant(String permission, String scopeType, String scopeId) {
    GrantDetail grant = org.mockito.Mockito.mock(GrantDetail.class);
    org.mockito.Mockito.when(grant.getPermissionCode()).thenReturn(permission);
    org.mockito.Mockito.when(grant.getScopeType()).thenReturn(scopeType);
    org.mockito.Mockito.when(grant.getScopeId()).thenReturn(scopeId);
    return grant;
  }

  private User user() {
    User user = new User();
    user.setId(7L);
    user.setNome("Ana Saúde");
    user.setEmail("ana@example.com");
    user.setAccountType(AccountType.ADMIN);
    user.setAtivo(true);
    return user;
  }
}
