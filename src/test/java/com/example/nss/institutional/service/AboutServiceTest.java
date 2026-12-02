package com.example.nss.institutional.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.institutional.exception.InstitutionalNotFoundException;
import com.example.nss.institutional.exception.InstitutionalVersionConflictException;
import com.example.nss.institutional.repository.AboutRevisionRow;
import com.example.nss.institutional.repository.InstitutionalAboutRepository;
import com.example.nss.shared.service.CacheEpochService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class AboutServiceTest {
  private final ObjectMapper json = new ObjectMapper();

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void returnsPublishedContentWithRevision() {
    var repository = mock(InstitutionalAboutRepository.class);
    when(repository.published())
        .thenReturn(
            new AboutRevisionRow("{\"mission\":\"Missão\",\"institutions\":[],\"team\":[]}", 2));

    JsonNode response = service(repository, mock(CacheEpochService.class)).published();

    assertEquals("Missão", response.path("mission").asText());
    assertEquals(2, response.path("revision").asInt());
  }

  @Test
  void returnsNotFoundWhenNoAboutRevisionIsPublished() {
    var repository = mock(InstitutionalAboutRepository.class);
    when(repository.published()).thenThrow(new EmptyResultDataAccessException(1));

    var error =
        assertThrows(
            InstitutionalNotFoundException.class,
            () -> service(repository, mock(CacheEpochService.class)).published());

    assertEquals("página Sobre não publicada", error.getMessage());
  }

  @Test
  void publishesValidContentAtExpectedRevision() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("chief@example.com", null, "ROLE_CHEFE_GERAL"));
    var repository = mock(InstitutionalAboutRepository.class);
    var epochs = mock(CacheEpochService.class);
    when(repository.latestRevision()).thenReturn(3);
    when(repository.userId("chief@example.com")).thenReturn(17L);
    JsonNode content = json("{\"mission\":\"Missão nova\",\"institutions\":[],\"team\":[]}");

    JsonNode response = service(repository, epochs).publish(content, 3);

    assertEquals(4, response.path("revision").asInt());
    verify(repository).lock();
    verify(repository).supersedePublished();
    verify(repository)
        .insert(
            org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.eq(4),
            org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.eq(17L));
    verify(epochs).bump("institutional");
  }

  @Test
  void rejectsStaleRevisionBeforeWriting() {
    var repository = mock(InstitutionalAboutRepository.class);
    when(repository.latestRevision()).thenReturn(4);

    assertThrows(
        InstitutionalVersionConflictException.class,
        () ->
            service(repository, mock(CacheEpochService.class))
                .publish(json("{\"mission\":\"ok\",\"institutions\":[],\"team\":[]}"), 3));
  }

  @Test
  void rejectsInvalidAboutShapesAndFields() {
    var repository = mock(InstitutionalAboutRepository.class);
    var service = service(repository, mock(CacheEpochService.class));
    List<JsonNode> invalid =
        List.of(
            json("[]"),
            json("{\"mission\":\" \",\"institutions\":[],\"team\":[]}"),
            json("{\"mission\":\"ok\",\"description\":1,\"institutions\":[],\"team\":[]}"),
            json("{\"mission\":\"ok\",\"institutions\":{},\"team\":[]}"),
            json("{\"mission\":\"ok\",\"institutions\":[],\"team\":{}}"),
            json("{\"mission\":\"ok\",\"institutions\":[{}],\"team\":[]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[{\"name\":\" \",\"level\":1}],\"team\":[]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[{\"name\":\"x\",\"level\":\"1\"}],\"team\":[]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[{\"name\":\"x\",\"level\":1,\"logoAssetId\":1}],\"team\":[]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[{\"name\":\"x\",\"level\":1,\"officialUrl\":1}],\"team\":[]}"),
            json("{\"mission\":\"ok\",\"institutions\":[],\"team\":[{}]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[],\"team\":[{\"displayName\":\" \",\"role\":\"x\"}]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[],\"team\":[{\"displayName\":\"x\",\"role\":\" \",\"bio\":\"ok\"}]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[],\"team\":[{\"displayName\":\"x\",\"role\":\"x\",\"bio\":1}]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[],\"team\":[{\"displayName\":\"x\",\"role\":\"x\",\"visible\":\"yes\"}]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[],\"team\":[{\"displayName\":\"x\",\"role\":\"x\",\"socialLinks\":{}}]}"),
            json(
                "{\"mission\":\"ok\",\"institutions\":[],\"team\":[{\"displayName\":\"x\",\"role\":\"x\",\"socialLinks\":[1]}]}"));

    for (JsonNode content : invalid)
      assertThrows(IllegalArgumentException.class, () -> service.publish(content, 0));
    assertThrows(IllegalArgumentException.class, () -> service.publish(null, 0));
  }

  private AboutService service(
      InstitutionalAboutRepository repository, CacheEpochService cacheEpochs) {
    return new AboutService(repository, json, cacheEpochs);
  }

  private JsonNode json(String value) {
    try {
      return json.readTree(value);
    } catch (Exception exception) {
      throw new IllegalArgumentException(exception);
    }
  }
}
