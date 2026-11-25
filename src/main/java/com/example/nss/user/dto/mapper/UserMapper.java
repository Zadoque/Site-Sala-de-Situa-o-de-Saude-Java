package com.example.nss.user.dto.mapper;

import com.example.nss.user.dto.response.GrantSummaryResponse;
import com.example.nss.user.dto.response.InvitationResponse;
import com.example.nss.user.dto.response.ManagedUserResponse;
import com.example.nss.user.dto.response.UserPageResponse;
import com.example.nss.user.dto.response.UserResponse;
import com.example.nss.user.dto.response.UserSummaryResponse;
import com.example.nss.user.entity.GrantSummary;
import com.example.nss.user.entity.InvitationView;
import com.example.nss.user.entity.ManagedUserView;
import com.example.nss.user.entity.User;
import com.example.nss.user.entity.UserAuthorizationSummary;
import com.example.nss.user.entity.UserPageView;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
@FunctionalInterface
public interface UserMapper {

  UserResponse toResponse(User user);

  default ManagedUserResponse toManagedResponse(ManagedUserView value) {
    return new ManagedUserResponse(
        value.id(),
        value.email(),
        value.name(),
        value.accountType(),
        value.active(),
        value.firstAccessPending(),
        value.passwordCreatedAt(),
        value.roles(),
        value.permissions(),
        value.grants().stream().map(this::toGrantSummaryResponse).toList());
  }

  default UserSummaryResponse toUserSummaryResponse(UserAuthorizationSummary value) {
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

  default GrantSummaryResponse toGrantSummaryResponse(GrantSummary value) {
    return new GrantSummaryResponse(value.permission(), value.scopeType(), value.clinicId());
  }

  default UserPageResponse toPageResponse(UserPageView value) {
    return new UserPageResponse(
        value.items().stream().map(this::toManagedResponse).toList(),
        value.page(),
        value.size(),
        value.hasNext(),
        value.totalItems());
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
