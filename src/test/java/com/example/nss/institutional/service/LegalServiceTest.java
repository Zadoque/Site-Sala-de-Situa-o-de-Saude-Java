package com.example.nss.institutional.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.institutional.dto.mapper.InstitutionalMapper;
import com.example.nss.institutional.exception.InstitutionalNotFoundException;
import com.example.nss.institutional.repository.InstitutionalLegalRepository;
import com.example.nss.institutional.repository.LegalRevisionRow;
import com.example.nss.shared.service.CacheEpochService;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class LegalServiceTest {
  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void mapsPublishedDocument() {
    var repository = mock(InstitutionalLegalRepository.class);
    when(repository.published("privacy-policy"))
        .thenReturn(
            new LegalRevisionRow(
                "privacy-policy",
                "<p>Privacidade</p>",
                3,
                OffsetDateTime.parse("2026-11-24T10:00:00Z")));

    var response =
        new LegalService(repository, mock(CacheEpochService.class), org.mapstruct.factory.Mappers.getMapper(InstitutionalMapper.class))
            .get("privacy-policy");

    assertEquals("privacy-policy", response.slug());
    assertEquals("<p>Privacidade</p>", response.html());
    assertEquals(3, response.revision());
  }

  @Test
  void returnsNotFoundWhenDocumentHasNoPublishedRevision() {
    var repository = mock(InstitutionalLegalRepository.class);
    when(repository.published("privacy-policy")).thenThrow(new EmptyResultDataAccessException(1));

    var error =
        assertThrows(
            InstitutionalNotFoundException.class,
            () ->
                new LegalService(
                        repository, mock(CacheEpochService.class), org.mapstruct.factory.Mappers.getMapper(InstitutionalMapper.class))
                    .get("privacy-policy"));

    assertEquals("documento não encontrado", error.getMessage());
  }

  @Test
  void publishesValidatedRevisionAndBumpsLegalEpoch() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("chief@example.com", null, "ROLE_CHEFE_GERAL"));
    var repository = mock(InstitutionalLegalRepository.class);
    var epochs = mock(CacheEpochService.class);
    when(repository.userId("chief@example.com")).thenReturn(17L);
    when(repository.nextRevision("privacy-policy")).thenReturn(4);

    var response =
        new LegalService(repository, epochs, org.mapstruct.factory.Mappers.getMapper(InstitutionalMapper.class))
            .publish("privacy-policy", "<p>Atualizada</p>", "approval-4");

    assertEquals(true, response.accepted());
    assertEquals(4, response.revision());
    verify(repository).lock("privacy-policy");
    verify(repository).supersedePublished("privacy-policy");
    verify(repository)
        .insert(
            org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.eq("privacy-policy"),
            org.mockito.ArgumentMatchers.eq(4),
            org.mockito.ArgumentMatchers.eq("<p>Atualizada</p>"),
            org.mockito.ArgumentMatchers.eq("approval-4"),
            org.mockito.ArgumentMatchers.eq(17L));
    verify(epochs).bump("legal");
  }

  @Test
  void rejectsInvalidSlugHtmlAndApprovalBeforePersistence() {
    var repository = mock(InstitutionalLegalRepository.class);
    var service =
        new LegalService(repository, mock(CacheEpochService.class), org.mapstruct.factory.Mappers.getMapper(InstitutionalMapper.class));

    assertThrows(
        IllegalArgumentException.class, () -> service.publish("Invalid Slug", "<p>ok</p>", "id"));
    assertThrows(
        IllegalArgumentException.class, () -> service.publish("privacy-policy", "  ", "id"));
    assertThrows(
        IllegalArgumentException.class, () -> service.publish("privacy-policy", "<p>ok</p>", " "));
  }
}
