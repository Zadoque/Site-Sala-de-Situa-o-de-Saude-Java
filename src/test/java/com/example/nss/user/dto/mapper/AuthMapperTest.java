package com.example.nss.user.dto.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.nss.user.dto.response.FirstAccessDetailsResponse;
import com.example.nss.user.dto.response.LoginResponse;
import com.example.nss.user.dto.response.MeResponse;
import com.example.nss.user.dto.response.StepUpResponse;
import com.example.nss.user.dto.response.UserResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class AuthMapperTest {
  private final AuthMapper mapper = Mappers.getMapper(AuthMapper.class);

  @Test
  void preservesAuthenticationResponseContracts() {
    var user = new UserResponse(7L, "Name", "user@example.org", true);
    var permissions = List.of("map.human.view");
    assertEquals(
        new MeResponse("user@example.org", "Name", true, permissions),
        mapper.toMeResponse(user, permissions));
    assertEquals(
        new LoginResponse("token", 900, user, "token", permissions),
        mapper.toLoginResponse("token", 900, user, permissions));
    assertEquals(new StepUpResponse("proof", 300), mapper.toStepUpResponse("proof"));
    assertEquals(
        new FirstAccessDetailsResponse("user@example.org"),
        mapper.toFirstAccessDetailsResponse("user@example.org"));
  }

  @Test
  void preservesNullableFieldsAndRejectsMissingCurrentUser() {
    assertEquals(new StepUpResponse(null, 300), mapper.toStepUpResponse(null));
    assertEquals(
        new FirstAccessDetailsResponse(null), mapper.toFirstAccessDetailsResponse(null));
    assertEquals(
        new LoginResponse(null, 0, null, null, null), mapper.toLoginResponse(null, 0, null, null));
    var user = new UserResponse(7L, null, null, false);
    assertNull(mapper.toMeResponse(user, null).permissions());
    assertThrows(NullPointerException.class, () -> mapper.toMeResponse(null, List.of()));
  }
}
