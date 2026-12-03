package com.example.nss.institutional.dto.mapper;

import com.example.nss.institutional.dto.request.TeamMemberRequest;
import com.example.nss.institutional.dto.response.TeamMemberResponse;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class TeamMapper {
  public TeamMemberResponse toResponse(TeamMemberRequest member) {
    return new TeamMemberResponse(
        member.id(),
        member.displayName(),
        member.role(),
        member.description(),
        member.photoAssetId(),
        member.socialLinks() == null ? List.of() : List.copyOf(member.socialLinks()),
        member.visible());
  }
}
