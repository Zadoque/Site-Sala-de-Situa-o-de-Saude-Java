package com.example.nss.user.dto.mapper;

import com.example.nss.user.dto.response.FirstAccessDetailsResponse;
import com.example.nss.user.dto.response.LoginResponse;
import com.example.nss.user.dto.response.MeResponse;
import com.example.nss.user.dto.response.StepUpResponse;
import com.example.nss.user.dto.response.UserResponse;
import java.util.List;
import java.util.Objects;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValueMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AuthMapper {
  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "email", source = "email")
  FirstAccessDetailsResponse toFirstAccessDetailsResponse(String email);

  default MeResponse toMeResponse(UserResponse user, List<String> permissions) {
    return mapMe(Objects.requireNonNull(user), permissions);
  }

  @Mapping(target = "email", source = "user.email")
  @Mapping(target = "name", source = "user.nome")
  @Mapping(target = "active", source = "user.ativo")
  @Mapping(target = "permissions", expression = "java(permissions)")
  MeResponse mapMe(UserResponse user, List<String> permissions);

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "accessToken", source = "accessToken")
  @Mapping(target = "token", source = "accessToken")
  @Mapping(target = "user", source = "user")
  @Mapping(target = "permissions", expression = "java(permissions)")
  LoginResponse toLoginResponse(
      String accessToken, long expiresIn, UserResponse user, List<String> permissions);

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "proof", source = "proof")
  @Mapping(target = "expiresInSeconds", constant = "300")
  StepUpResponse toStepUpResponse(String proof);
}
