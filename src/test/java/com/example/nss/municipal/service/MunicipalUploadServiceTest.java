package com.example.nss.municipal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.municipal.dto.mapper.MunicipalUploadMapper;
import com.example.nss.municipal.dto.request.UploadContent;
import com.example.nss.municipal.exception.DuplicateUploadException;
import com.example.nss.municipal.repository.MunicipalUploadRepository;
import com.example.nss.municipal.repository.MunicipalUploadRow;
import com.example.nss.municipal.security.MunicipalUploadAuthorization;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class MunicipalUploadServiceTest {
  private static final MunicipalUploadMapper MAPPER =
      Mappers.getMapper(MunicipalUploadMapper.class);

  private final MunicipalUploadRepository repository = mock(MunicipalUploadRepository.class);
  @TempDir Path tempDir;

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void rejectsInvalidPageBoundsBeforeQueryingRepository() {
    assertThrows(IllegalArgumentException.class, () -> service().page(null, 0, 61));
  }

  @Test
  void pageMapsRowsAndPreservesScopeArguments() {
    var row = row();
    when(repository.findUserId("agent@test")).thenReturn(17L);
    when(repository.count("1234567", 17L, true)).thenReturn(1L);
    when(repository.page("1234567", 17L, true, 0, 20)).thenReturn(List.of(row));

    var result = service(agent("ROLE_ANALISTA_DADOS")).page("1234567", 0, 20);

    assertEquals(1, result.totalElements());
    assertEquals(row.id(), result.items().getFirst().id());
    verify(repository).page("1234567", 17L, true, 0, 20);
  }

  @Test
  void findMapsRepositoryRowForPrincipal() {
    UUID id = UUID.randomUUID();
    when(repository.findUserId("agent@test")).thenReturn(17L);
    when(repository.find(id, 17L, false)).thenReturn(row(id));

    assertEquals(id, service().find(id).id());
  }

  @Test
  void acceptsValidationAndClearsReasonBeforeRecording() {
    UUID id = UUID.randomUUID();
    when(repository.findUserId("reviewer@test")).thenReturn(29L);
    when(repository.validate(id, "VALID", null)).thenReturn(1);
    when(repository.find(id, 29L, true)).thenReturn(row(id));

    service(reviewer()).validate(id, "ACCEPT", " approved ");

    verify(repository).insertValidation(id, "VALID", "ACCEPT", "approved", 29L);
  }

  @Test
  void rejectsUnavailableUploadValidation() {
    UUID id = UUID.randomUUID();
    when(repository.findUserId("reviewer@test")).thenReturn(29L);
    when(repository.validate(id, "REJECTED", "invalid data")).thenReturn(0);

    assertThrows(
        IllegalArgumentException.class,
        () -> service(reviewer()).validate(id, "REJECT", " invalid data "));
  }

  @Test
  void mapsUnknownDecisionToQuarantine() {
    UUID id = UUID.randomUUID();
    when(repository.findUserId("reviewer@test")).thenReturn(29L);
    when(repository.validate(id, "QUARANTINED", "needs review")).thenReturn(1);
    when(repository.find(id, 29L, true)).thenReturn(row(id));

    service(reviewer()).validate(id, "OTHER", " needs review ");

    verify(repository).insertValidation(id, "QUARANTINED", "OTHER", "needs review", 29L);
  }

  @Test
  void receivesSafeUploadAndPersistsItBeforeReturning() throws Exception {
    UUID key = UUID.randomUUID();
    prepareReceive(key, 1024);

    var response =
        service()
            .receive(
                "1234567",
                "DENGUE",
                "2026-10",
                csv("report.csv", "a,b\n1,2"),
                null,
                key.toString());

    assertEquals("VALIDATING", response.status());
    assertTrue(Files.isRegularFile(tempDir.resolve("municipal").resolve(response.id().toString())));
    verify(repository).completeIdempotency(17L, response.id(), key);
  }

  @Test
  void quarantinesCsvFormulaDuringReceive() {
    UUID key = UUID.randomUUID();
    prepareReceive(key, 1024);

    var response =
        service()
            .receive(
                "1234567", "DENGUE", "2026-10", csv("report.csv", "=1+1"), null, key.toString());

    assertEquals("QUARANTINED", response.status());
  }

  @Test
  void quarantinesUnsupportedFilenameEvenWhenPayloadIsPlainText() {
    UUID key = UUID.randomUUID();
    prepareReceive(key, 1024);

    var response =
        service()
            .receive(
                "1234567", "DENGUE", "2026-10", csv("report.pdf", "1,2"), null, key.toString());

    assertEquals("QUARANTINED", response.status());
  }

  @Test
  void rejectsInactiveMemberAndOversizedFileBeforeClaimingKey() {
    UUID key = UUID.randomUUID();
    when(repository.findUserId("agent@test")).thenReturn(17L);
    when(repository.isActiveMember(17L, "1234567")).thenReturn(false);
    assertThrows(
        org.springframework.security.access.AccessDeniedException.class,
        () ->
            service()
                .receive(
                    "1234567",
                    "DENGUE",
                    "2026-10",
                    csv("report.csv", "1,2"),
                    null,
                    key.toString()));
    verify(repository, org.mockito.Mockito.never())
        .insertIdempotency(anyLong(), any(), any(), any());

    when(repository.isActiveMember(17L, "1234567")).thenReturn(true);
    when(repository.maxUploadSize()).thenReturn(1L);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service()
                .receive(
                    "1234567",
                    "DENGUE",
                    "2026-10",
                    csv("report.csv", "1,2"),
                    null,
                    key.toString()));
  }

  @Test
  void rejectsDuplicateAndInvalidIdempotencyKeys() {
    UUID key = UUID.randomUUID();
    prepareReceive(key, 1024);
    when(repository.findDuplicate(eq("1234567"), eq("DENGUE"), eq("2026-10"), any()))
        .thenReturn(UUID.randomUUID());
    assertThrows(
        DuplicateUploadException.class,
        () ->
            service()
                .receive(
                    "1234567",
                    "DENGUE",
                    "2026-10",
                    csv("report.csv", "1,2"),
                    null,
                    key.toString()));

    assertThrows(
        IllegalArgumentException.class,
        () ->
            service()
                .receive(
                    "1234567", "DENGUE", "2026-10", csv("report.csv", "1,2"), null, "invalid-key"));
  }

  @Test
  void replaysCompletedIdempotentReceiveWithoutWritingAnotherFile() throws Exception {
    UUID key = UUID.randomUUID();
    prepareReceive(key, 1024);
    var file = csv("report.csv", "1,2");
    var service = service();
    var original = service.receive("1234567", "DENGUE", "2026-10", file, null, key.toString());
    var fingerprint = ArgumentCaptor.forClass(String.class);
    verify(repository).insertIdempotency(eq(17L), any(), eq(key), fingerprint.capture());
    when(repository.idempotency(17L, "POST:/api/v1/municipal/uploads", key))
        .thenReturn(
            new MunicipalUploadRepository.IdempotencyRow(
                fingerprint.getValue(), "COMPLETED", original.id().toString()));
    when(repository.find(original.id(), 17L, false)).thenReturn(row(original.id()));

    var replay = service.receive("1234567", "DENGUE", "2026-10", file, null, key.toString());

    assertEquals(original.id(), replay.id());
    assertFalse(
        Files.exists(tempDir.resolve("municipal").resolve(original.id().toString() + ".part")));
  }

  @Test
  void cleansTemporaryAndStoredFilesWhenPersistenceFails() throws Exception {
    UUID key = UUID.randomUUID();
    prepareReceive(key, 1024);
    doThrow(new IllegalStateException("db unavailable"))
        .when(repository)
        .insertUpload(
            any(), any(), anyLong(), any(), any(), any(), any(), any(), anyLong(), anyLong(), any(),
            any(), any(), any());

    assertThrows(
        IllegalArgumentException.class,
        () ->
            service()
                .receive(
                    "1234567",
                    "DENGUE",
                    "2026-10",
                    csv("report.csv", "1,2"),
                    null,
                    key.toString()));
    try (var files = Files.walk(tempDir)) {
      assertFalse(files.anyMatch(Files::isRegularFile));
    }
  }

  @Test
  void downloadsOnlyValidatedFilesInsideConfiguredRoot() throws Exception {
    UUID id = UUID.randomUUID();
    Path stored = tempDir.resolve("municipal").resolve(id.toString());
    Files.createDirectories(stored.getParent());
    Files.writeString(stored, "data");
    when(repository.findDownload(id))
        .thenReturn(new MunicipalUploadRepository.DownloadRow("municipal/" + id, "VALID"));

    var resource = service(reviewer()).download(id);

    assertTrue(resource.exists());
    assertEquals("data", Files.readString(resource.getFile().toPath()));
  }

  @Test
  void rejectsUnvalidatedAndTraversalDownloads() {
    UUID id = UUID.randomUUID();
    when(repository.findDownload(id))
        .thenReturn(new MunicipalUploadRepository.DownloadRow("municipal/file", "VALIDATING"));
    assertThrows(IllegalArgumentException.class, () -> service(reviewer()).download(id));

    when(repository.findDownload(id))
        .thenReturn(new MunicipalUploadRepository.DownloadRow("../outside.csv", "VALID"));
    var error =
        assertThrows(
            com.example.nss.shared.exception.ServiceFailure.class,
            () -> service(reviewer()).download(id));
    assertEquals(
        com.example.nss.shared.exception.ServiceFailure.Kind.MISSING_RESOURCE, error.kind());
  }

  private void prepareReceive(UUID key, long limit) {
    when(repository.findUserId("agent@test")).thenReturn(17L);
    when(repository.isActiveMember(17L, "1234567")).thenReturn(true);
    when(repository.maxUploadSize()).thenReturn(limit);
    when(repository.insertIdempotency(
            eq(17L), eq("POST:/api/v1/municipal/uploads"), eq(key), any(String.class)))
        .thenReturn(true);
    when(repository.findDuplicate(eq("1234567"), eq("DENGUE"), eq("2026-10"), any()))
        .thenReturn(null);
  }

  private MunicipalUploadService service() {
    return service(agent());
  }

  private MunicipalUploadService service(Authentication authentication) {
    SecurityContextHolder.getContext().setAuthentication(authentication);
    return new MunicipalUploadService(
        repository, tempDir.toString(), MAPPER, new MunicipalUploadAuthorization(repository));
  }

  private Authentication agent() {
    return agent("ROLE_REPRESENTANTE_MUNICIPAL");
  }

  private Authentication agent(String role) {
    return new TestingAuthenticationToken("agent@test", null, role);
  }

  private Authentication reviewer() {
    return new TestingAuthenticationToken("reviewer@test", null, "ROLE_ANALISTA_DADOS");
  }

  private UploadContent csv(String filename, String text) {
    byte[] bytes = text.getBytes();
    return new UploadContent(
        filename, "text/csv", bytes.length, () -> new ByteArrayInputStream(bytes));
  }

  private MunicipalUploadRow row() {
    return row(UUID.randomUUID());
  }

  private MunicipalUploadRow row(UUID id) {
    return new MunicipalUploadRow(id, "1234567", "DENGUE", "2026-10", "hash", "VALID", null, 1024);
  }
}
