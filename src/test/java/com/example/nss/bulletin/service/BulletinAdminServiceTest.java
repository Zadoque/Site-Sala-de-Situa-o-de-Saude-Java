package com.example.nss.bulletin.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.bulletin.dto.mapper.PublicBulletinMapper;
import com.example.nss.bulletin.repository.BulletinAdminRepository;
import com.example.nss.shared.service.CacheEpochService;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class BulletinAdminServiceTest {
  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void agentWithoutActiveApprovalGrantCannotDecide() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken(
                "agent@example.com", "n/a", "ROLE_AGENTE_EPIDEMIOLOGICO"));
    BulletinAdminRepository repository = mock(BulletinAdminRepository.class);
    when(repository.userId("agent@example.com")).thenReturn(7L);
    when(repository.canApprove(eq(7L), org.mockito.ArgumentMatchers.any(UUID.class)))
        .thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () ->
            new BulletinAdminService(
                    repository,
                    mock(CacheEpochService.class),
                    org.mapstruct.factory.Mappers.getMapper(PublicBulletinMapper.class),
                    new com.fasterxml.jackson.databind.ObjectMapper())
                .decision(UUID.randomUUID(), "APPROVE", null, 1L, UUID.randomUUID().toString()));
    org.mockito.Mockito.verify(repository).userId("agent@example.com");
  }

  @Test
  void pageRequiresReviewerRoleBeforeRepositoryAccess() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("admin@example.com", "n/a", "ROLE_ADMINISTRADOR"));
    BulletinAdminRepository repository = mock(BulletinAdminRepository.class);

    assertThrows(
        AccessDeniedException.class,
        () ->
            new BulletinAdminService(
                    repository,
                    mock(CacheEpochService.class),
                    org.mapstruct.factory.Mappers.getMapper(PublicBulletinMapper.class),
                    new com.fasterxml.jackson.databind.ObjectMapper())
                .page(null, null, 0, 20));
    org.mockito.Mockito.verifyNoInteractions(repository);
  }

  @Test
  void decisionRejectsAdminRoleOutsideBulletinRfcBeforeRepositoryAccess() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("admin@example.com", "n/a", "ROLE_ADMINISTRADOR"));
    BulletinAdminRepository repository = mock(BulletinAdminRepository.class);

    assertThrows(
        AccessDeniedException.class,
        () ->
            new BulletinAdminService(
                    repository,
                    mock(CacheEpochService.class),
                    org.mapstruct.factory.Mappers.getMapper(PublicBulletinMapper.class),
                    new com.fasterxml.jackson.databind.ObjectMapper())
                .decision(UUID.randomUUID(), "APPROVE", null, 0, UUID.randomUUID().toString()));
    org.mockito.Mockito.verifyNoInteractions(repository);
  }

  @Test
  void unpublishRejectsDirectServiceCallWithoutChiefRoleBeforeRepositoryAccess() {
    BulletinAdminRepository repository = mock(BulletinAdminRepository.class);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken(
                "agent@example.com", "n/a", "ROLE_AGENTE_EPIDEMIOLOGICO"));

    assertThrows(
        AccessDeniedException.class,
        () ->
            new BulletinAdminService(
                    repository,
                    mock(CacheEpochService.class),
                    org.mapstruct.factory.Mappers.getMapper(PublicBulletinMapper.class),
                    new com.fasterxml.jackson.databind.ObjectMapper())
                .unpublish(UUID.randomUUID(), 1L, "reason", UUID.randomUUID().toString()));
    org.mockito.Mockito.verifyNoInteractions(repository);
  }
}
