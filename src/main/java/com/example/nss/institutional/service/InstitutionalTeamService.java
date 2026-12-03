package com.example.nss.institutional.service;

import com.example.nss.institutional.dto.mapper.TeamMapper;
import com.example.nss.institutional.dto.request.TeamMemberRequest;
import com.example.nss.institutional.dto.request.TeamRequest;
import com.example.nss.institutional.dto.response.TeamResponse;
import com.example.nss.institutional.exception.InstitutionalNotFoundException;
import com.example.nss.institutional.exception.InstitutionalVersionConflictException;
import com.example.nss.institutional.repository.InstitutionalTeamRepository;
import com.example.nss.shared.service.CacheEpochService;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class InstitutionalTeamService {
  private static final TypeReference<List<TeamMemberRequest>> TEAM_TYPE = new TypeReference<>() {};

  private final InstitutionalTeamRepository repository;
  private final ObjectMapper mapper;
  private final TeamMapper teamMapper;
  private final CacheEpochService cacheEpochs;

  public TeamResponse publicTeam() {
    TeamResponse team = currentTeam();
    return new TeamResponse(
        team.team().stream().filter(member -> member.visible()).toList(),
        team.revision());
  }

  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public TeamResponse administrativeTeam() {
    return currentTeam();
  }

  @Transactional
  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public TeamResponse publish(TeamRequest request, long expectedRevision) {
    validate(request);
    repository.lock();
    int current = repository.latestRevision();
    if (current != expectedRevision) throw new InstitutionalVersionConflictException();
    for (TeamMemberRequest member : request.team())
      if (member.photoAssetId() != null && !repository.imageAssetExists(member.photoAssetId()))
        throw new IllegalArgumentException("fotografia da equipe inválida");

    int revision = current + 1;
    long actor = repository.userId(authenticatedPrincipal());
    try {
      repository.supersedePublished();
      repository.insert(UUID.randomUUID(), revision, mapper.writeValueAsString(request), actor);
    } catch (Exception e) {
      throw new IllegalStateException("não foi possível publicar a equipe", e);
    }
    cacheEpochs.bump("institutional");
    return response(request.team(), revision);
  }

  private TeamResponse currentTeam() {
    try {
      var revision = repository.published();
      var content = mapper.readTree(revision.contentJson());
      List<TeamMemberRequest> team = mapper.convertValue(content.path("team"), TEAM_TYPE);
      return response(team, revision.revisionNumber());
    } catch (EmptyResultDataAccessException e) {
      return response(List.of(), 0);
    } catch (Exception e) {
      throw new IllegalStateException("equipe institucional inválida", e);
    }
  }

  private TeamResponse response(List<TeamMemberRequest> members, int revision) {
    return new TeamResponse(members.stream().map(teamMapper::toResponse).toList(), revision);
  }

  private void validate(TeamRequest request) {
    if (request == null || request.team() == null)
      throw new IllegalArgumentException("equipe institucional inválida");
    var ids = new HashSet<String>();
    for (TeamMemberRequest member : request.team()) {
      if (member == null
          || blank(member.id())
          || blank(member.displayName())
          || blank(member.role())
          || member.visible() == null
          || !ids.add(member.id()))
        throw new IllegalArgumentException("integrante da equipe inválido ou duplicado");
      if (member.description() != null && member.description().length() > 2000)
        throw new IllegalArgumentException("descrição do integrante excede o limite");
      if (member.socialLinks() != null
          && member.socialLinks().stream().anyMatch(link -> link == null || link.isBlank()))
        throw new IllegalArgumentException("rede social inválida");
    }
  }

  private boolean blank(String value) {
    return value == null || value.isBlank();
  }

  private String authenticatedPrincipal() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || "anonymousUser".equals(authentication.getPrincipal()))
      throw new org.springframework.security.access.AccessDeniedException(
          "Autenticação necessária para administrar a equipe");
    return authentication.getName();
  }
}
