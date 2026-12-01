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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PostalCodeServiceTest {
  @Mock PostalCodeRepository repository;
  @Mock AuthRateLimiter rateLimiter;
  @Mock ObjectMapper mapper;

  @Test
  void normalizesCepUsesCachedValueAndRegistersRateLimit() {
    var cached =
        new com.example.nss.veterinary.dto.response.PostalCodeResponse(
            "28000000", "Rua Teste", "Centro", "Campos", "RJ", "TEST");
    when(repository.findCached("28000000"))
        .thenReturn(new PostalCodeRow("28000000", "Rua Teste", "Centro", "Campos", "RJ", "TEST"));

    var result =
        new PostalCodeService(repository, mapper, rateLimiter, new PostalCodeMapper())
            .lookup("28.000-000", "agent@nss.test");

    assertEquals(cached, result);
    verify(rateLimiter).registerPostalCodeAttempt("agent@nss.test");
    verify(repository).findCached("28000000");
  }

  @Test
  void rejectsInvalidCepBeforeCallingProviderOrRateLimiter() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new PostalCodeService(repository, mapper, rateLimiter, new PostalCodeMapper())
                .lookup("123", "agent@nss.test"));
    verifyNoInteractions(rateLimiter, repository, mapper);
  }
}
