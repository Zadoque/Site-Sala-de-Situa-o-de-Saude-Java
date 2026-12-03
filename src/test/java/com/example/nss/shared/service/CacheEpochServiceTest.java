package com.example.nss.shared.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.shared.repository.CacheEpochRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CacheEpochServiceTest {
  private final CacheEpochRepository repository = mock(CacheEpochRepository.class);
  private final CacheEpochService service =
      new CacheEpochService(repository, new com.example.nss.shared.dto.mapper.CacheEpochMapper());

  @Test
  void onlyAllowsKnownNamespaces() {
    service.bump("posts");
    verify(repository).increment("posts");
    assertThrows(IllegalArgumentException.class, () -> service.bump("unknown"));
  }

  @Test
  void returnsCurrentEpochsFromRepository() {
    when(repository.current()).thenReturn(Map.of("posts", 4L));

    assertEquals(4L, service.current().posts());
  }
}
