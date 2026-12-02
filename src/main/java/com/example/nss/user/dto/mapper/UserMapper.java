package com.example.nss.user.dto.mapper;

import com.example.nss.user.dto.response.GrantSummaryResponse;
import com.example.nss.user.dto.response.InvitationResponse;
import com.example.nss.user.dto.response.ManagedUserResponse;
import com.example.nss.user.dto.response.UserPageResponse;
import com.example.nss.user.dto.response.UserResponse;
import com.example.nss.user.dto.response.UserSummaryResponse;
import com.example.nss.user.entity.InvitationView;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.IdentityAuthorizationRepository.AuthorizationSummary;
import com.example.nss.user.repository.IdentityAuthorizationRepository.GrantSummaryProjection;
import com.example.nss.user.repository.UserRepository.GrantDetail;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
@FunctionalInterface
public interface UserMapper {

  UserResponse toResponse(User user);

  default ManagedUserResponse toManagedResponse(
      User user,
      boolean firstAccessPending,
      java.util.List<String> roles,
      java.util.List<String> permissions,
      java.util.List<GrantDetail> grants) {
    return new ManagedUserResponse(
        user.getId(),
        user.getEmail(),
        user.getNome(),
        user.getAccountType(),
        user.isAtivo(),
        firstAccessPending,
        user.getPasswordCreatedAt(),
        roles,
        permissions,
        grants.stream()
            .map(
                grant ->
                    new GrantSummaryResponse(
                        grant.getPermissionCode(), grant.getScopeType(), grant.getScopeId()))
            .toList());
  }

  default UserSummaryResponse toUserSummaryResponse(AuthorizationSummary value) {
    return new UserSummaryResponse(
        value.id(),
        value.displayName(),
        value.email(),
        value.roles(),
        value.permissions(),
        value.accountVersion(),
        value.active(),
        value.grants().stream().map(this::toGrantSummaryResponse).toList());
  }

  default GrantSummaryResponse toGrantSummaryResponse(GrantSummaryProjection value) {
    return new GrantSummaryResponse(value.permission(), value.scopeType(), value.clinicId());
  }

  default InvitationResponse toInvitationResponse(InvitationView value) {
    return new InvitationResponse(
        value.id(),
        value.userId(),
        value.email(),
        value.accountType(),
        value.status(),
        value.sentAt(),
        value.expiresAt());
  }
}
