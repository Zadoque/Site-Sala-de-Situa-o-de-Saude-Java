package com.example.nss.veterinary.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.veterinary.dto.mapper.PostalCodeMapper;
import com.example.nss.veterinary.repository.PostalCodeRepository;
import com.example.nss.veterinary.repository.PostalCodeRepository.PostalCodeRow;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class PostalCodeServiceTest {
  @Mock PostalCodeRepository repository;
  @Mock AuthRateLimiter rateLimiter;
  @Mock ObjectMapper mapper;

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void normalizesCepUsesCachedValueAndRegistersRateLimit() {
    authenticate("agent@nss.test", "ROLE_AGENTE_EPIDEMIOLOGICO");
    var cached =
        new com.example.nss.veterinary.dto.response.PostalCodeResponse(
            "28000000", "Rua Teste", "Centro", "Campos", "RJ", "TEST");
    when(repository.findCached("28000000"))
        .thenReturn(new PostalCodeRow("28000000", "Rua Teste", "Centro", "Campos", "RJ", "TEST"));

    var result =
        new PostalCodeService(repository, mapper, rateLimiter, org.mapstruct.factory.Mappers.getMapper(PostalCodeMapper.class))
            .lookup("28.000-000");

    assertEquals(cached, result);
    verify(rateLimiter).registerPostalCodeAttempt("agent@nss.test");
    verify(repository).findCached("28000000");
  }

  @Test
  void rejectsInvalidCepBeforeCallingProviderOrRateLimiter() {
    authenticate("agent@nss.test", "ROLE_AGENTE_EPIDEMIOLOGICO");
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new PostalCodeService(repository, mapper, rateLimiter, org.mapstruct.factory.Mappers.getMapper(PostalCodeMapper.class))
                .lookup("123"));
    verifyNoInteractions(rateLimiter, repository, mapper);
  }

  @Test
  void deniesDirectLookupWithoutAnAllowedRoleBeforeRateLimitOrRepositoryAccess() {
    authenticate("user@nss.test", "ROLE_USER");

    assertThrows(
        AccessDeniedException.class,
        () ->
            new PostalCodeService(repository, mapper, rateLimiter, org.mapstruct.factory.Mappers.getMapper(PostalCodeMapper.class))
                .lookup("28000000"));

    verifyNoInteractions(rateLimiter, repository, mapper);
  }

  private void authenticate(String principal, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken(principal, null, role));
  }
}
