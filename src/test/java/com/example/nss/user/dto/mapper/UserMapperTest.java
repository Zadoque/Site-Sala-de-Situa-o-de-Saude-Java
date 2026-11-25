package com.example.nss.user.dto.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.GrantSummary;
import com.example.nss.user.entity.ManagedUserView;
import com.example.nss.user.entity.User;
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
            new ManagedUserView(
                user.getId(),
                user.getEmail(),
                user.getNome(),
                user.getAccountType(),
                user.isAtivo(),
                true,
                user.getPasswordCreatedAt(),
                List.of("ADMIN"),
                List.of("map.human.view"),
                List.of(new GrantSummary("map.human.view", "STATE", "RJ"))));

    assertEquals(user.getId(), response.id());
    assertEquals(user.getNome(), response.name());
    assertEquals(user.getAccountType(), response.accountType());
    assertTrue(response.active());
    assertTrue(response.firstAccessPending());
    assertEquals(List.of("ADMIN"), response.roles());
    assertEquals(List.of("map.human.view"), response.permissions());
    assertEquals("RJ", response.grants().getFirst().clinicId());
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
