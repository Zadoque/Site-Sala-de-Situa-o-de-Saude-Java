package com.example.nss.user.dto.mapper;

import com.example.nss.user.dto.response.FirstAccessDetailsResponse;
import com.example.nss.user.dto.response.LoginResponse;
import com.example.nss.user.dto.response.MeResponse;
import com.example.nss.user.dto.response.StepUpResponse;
import com.example.nss.user.dto.response.UserResponse;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AuthMapper {
  public FirstAccessDetailsResponse toFirstAccessDetailsResponse(String email) {
    return new FirstAccessDetailsResponse(email);
  }

  public MeResponse toMeResponse(UserResponse user, List<String> permissions) {
    return new MeResponse(user.email(), user.nome(), user.ativo(), permissions);
  }

  public LoginResponse toLoginResponse(
      String accessToken, long expiresIn, UserResponse user, List<String> permissions) {
    return new LoginResponse(accessToken, expiresIn, user, accessToken, permissions);
  }

  public StepUpResponse toStepUpResponse(String proof) {
    return new StepUpResponse(proof, 300);
  }
}
