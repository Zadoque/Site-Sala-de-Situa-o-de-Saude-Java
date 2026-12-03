package com.example.nss.user.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AccessRequestRequest(
    @NotBlank @Size(min = 2, max = 150) String name,
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Size(min = 20, max = 4000) String reason,
    @NotEmpty @Size(max = 2)
        List<@NotNull @Pattern(regexp = "map\\.(human|animal)\\.view") String> requestedPermissions,
    @AssertTrue boolean reviewConfirmed,
    @AssertTrue boolean privacyNoticeAcknowledged) {
  @AssertTrue
  public boolean hasDistinctPermissions() {
    return requestedPermissions != null
        && requestedPermissions.stream().distinct().count() == requestedPermissions.size();
  }
}
