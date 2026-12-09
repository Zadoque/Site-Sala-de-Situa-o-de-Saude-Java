package com.example.nss.shared.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.shared.dto.mapper.CacheEpochMapper;
import com.example.nss.shared.dto.response.CacheEpochResponse;
import com.example.nss.shared.repository.CacheEpochRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class CacheEpochServiceTest {
  private final CacheEpochRepository repository = mock(CacheEpochRepository.class);
  private final CacheEpochService service =
      new CacheEpochService(repository, Mappers.getMapper(CacheEpochMapper.class));

  @Test
  void onlyAllowsKnownNamespaces() {
    service.bump("posts");
    verify(repository).increment("posts");
    assertThrows(IllegalArgumentException.class, () -> service.bump("unknown"));
  }

  @Test
  void returnsCurrentEpochsFromRepository() {
    when(repository.current()).thenReturn(Map.of("posts", 4L));

    assertEquals(new CacheEpochResponse(4L, 0L, 0L), service.current());
  }

  @Test
  void preservesExplicitEpochsAndDefaultsMissingKeys() {
    var mapper = Mappers.getMapper(CacheEpochMapper.class);
    assertEquals(new CacheEpochResponse(0L, 0L, 0L), mapper.toResponse(Map.of()));
    assertEquals(
        new CacheEpochResponse(1L, 2L, 3L),
        mapper.toResponse(Map.of("posts", 1L, "bulletins", 2L, "institutional", 3L)));
    assertThrows(NullPointerException.class, () -> mapper.toResponse(null));
  }
}
