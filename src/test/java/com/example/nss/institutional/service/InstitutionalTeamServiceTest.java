package com.example.nss.institutional.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.nss.institutional.dto.mapper.TeamMapper;
import com.example.nss.institutional.dto.request.TeamMemberRequest;
import com.example.nss.institutional.dto.request.TeamRequest;
import com.example.nss.institutional.exception.InstitutionalVersionConflictException;
import com.example.nss.institutional.repository.InstitutionalTeamRepository;
import com.example.nss.institutional.repository.TeamRevisionRow;
import com.example.nss.shared.service.CacheEpochService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class InstitutionalTeamServiceTest {
  private static final TeamMapper MAPPER = Mappers.getMapper(TeamMapper.class);

  private final ObjectMapper json = new ObjectMapper();

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void publicTeamExcludesHiddenMembers() {
    var repository = mock(InstitutionalTeamRepository.class);
    when(repository.published())
        .thenReturn(
            new TeamRevisionRow(
                "{\"team\":["
                    + "{\"id\":\"coord\",\"displayName\":\"Ana\",\"role\":\"Coordenação\",\"visible\":true},"
                    + "{\"id\":\"former\",\"displayName\":\"Bia\",\"role\":\"Pesquisadora\",\"visible\":false}]}",
                7));

    var response = service(repository, mock(CacheEpochService.class)).publicTeam();

    assertEquals(7, response.revision());
    assertEquals(1, response.team().size());
    assertEquals("coord", response.team().getFirst().id());
  }

  @Test
  void administrativeTeamIncludesHiddenMembers() {
    var repository = mock(InstitutionalTeamRepository.class);
    when(repository.published())
        .thenReturn(
            new TeamRevisionRow(
                "{\"mission\":\"não expor\",\"team\":["
                    + "{\"id\":\"former\",\"displayName\":\"Bia\",\"role\":\"Pesquisadora\",\"visible\":false}]}",
                3));

    var response = service(repository, mock(CacheEpochService.class)).administrativeTeam();

    assertEquals("former", response.team().getFirst().id());
    assertEquals(false, response.team().getFirst().visible());
  }

  @Test
  void emptyTeamIsAvailableBeforeFirstPublication() {
    var repository = mock(InstitutionalTeamRepository.class);
    when(repository.published()).thenThrow(new EmptyResultDataAccessException(1));

    var response = service(repository, mock(CacheEpochService.class)).publicTeam();

    assertEquals(List.of(), response.team());
    assertEquals(0, response.revision());
  }

  @Test
  void publishesOnlyTeamAtExpectedRevisionAndInvalidatesCache() throws Exception {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("chief@example.com", null, "ROLE_CHEFE_GERAL"));
    var repository = mock(InstitutionalTeamRepository.class);
    var epochs = mock(CacheEpochService.class);
    UUID photo = UUID.randomUUID();
    when(repository.latestRevision()).thenReturn(3);
    when(repository.userId("chief@example.com")).thenReturn(17L);
    when(repository.imageAssetExists(photo)).thenReturn(true);
    var request =
        new TeamRequest(
            List.of(
                new TeamMemberRequest(
                    "coord",
                    "Ana Silva",
                    "Coordenação",
                    "Pesquisadora em saúde pública",
                    photo,
                    List.of("https://example.org/ana"),
                    true)));

    var response = service(repository, epochs).publish(request, 3);

    assertEquals(4, response.revision());
    verify(repository).lock();
    verify(repository).supersedePublished();
    var stored = org.mockito.ArgumentCaptor.forClass(String.class);
    verify(repository).insert(any(), eq(4), stored.capture(), eq(17L));
    JsonNode content = json.readTree(stored.getValue());
    assertEquals(
        List.of("team"), content.propertyStream().map(java.util.Map.Entry::getKey).toList());
    assertEquals("coord", content.path("team").get(0).path("id").asText());
    verify(epochs).bump("institutional");
  }

  @Test
  void rejectsStaleRevisionBeforeChangingPublishedTeam() {
    var repository = mock(InstitutionalTeamRepository.class);
    when(repository.latestRevision()).thenReturn(4);
    var request = new TeamRequest(List.of(member("coord", true)));

    assertThrows(
        InstitutionalVersionConflictException.class,
        () -> service(repository, mock(CacheEpochService.class)).publish(request, 3));
    verify(repository).lock();
    verify(repository).latestRevision();
    verify(repository, org.mockito.Mockito.never()).supersedePublished();
  }

  @Test
  void rejectsDuplicateIdsAndUnapprovedNonImageAssetsBeforeWriting() {
    var repository = mock(InstitutionalTeamRepository.class);
    when(repository.latestRevision()).thenReturn(0);
    var service = service(repository, mock(CacheEpochService.class));
    var duplicate = new TeamRequest(List.of(member("same", true), member("same", false)));
    assertThrows(IllegalArgumentException.class, () -> service.publish(duplicate, 0));
    verifyNoInteractions(repository);

    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("chief@example.com", null, "ROLE_CHEFE_GERAL"));
    UUID image = UUID.randomUUID();
    when(repository.userId("chief@example.com")).thenReturn(17L);
    when(repository.imageAssetExists(image)).thenReturn(false);
    var withMissingImage =
        new TeamRequest(
            List.of(
                new TeamMemberRequest(
                    "coord", "Ana", "Coordenação", null, image, List.of(), true)));

    assertThrows(IllegalArgumentException.class, () -> service.publish(withMissingImage, 0));
    verify(repository).lock();
    verify(repository).latestRevision();
    verify(repository).imageAssetExists(image);
    verify(repository, org.mockito.Mockito.never())
        .insert(any(), any(Integer.class), any(), any(Long.class));
  }

  private InstitutionalTeamService service(
      InstitutionalTeamRepository repository, CacheEpochService cacheEpochs) {
    return new InstitutionalTeamService(repository, json, MAPPER, cacheEpochs);
  }

  private TeamMemberRequest member(String id, boolean visible) {
    return new TeamMemberRequest(id, "Nome " + id, "Cargo", null, null, List.of(), visible);
  }
}
