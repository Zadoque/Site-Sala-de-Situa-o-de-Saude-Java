package com.example.nss.institutional.dto.mapper;

import com.example.nss.institutional.dto.request.TeamMemberRequest;
import com.example.nss.institutional.dto.response.TeamMemberResponse;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface TeamMapper {
  @Mapping(
      target = "socialLinks",
      expression =
          "java(member.socialLinks() == null ? List.of() : List.copyOf(member.socialLinks()))")
  @Mapping(target = "visible", expression = "java(member.visible().booleanValue())")
  TeamMemberResponse toResponse(TeamMemberRequest member);
}
