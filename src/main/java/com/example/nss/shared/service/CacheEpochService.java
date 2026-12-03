package com.example.nss.shared.service;

import com.example.nss.shared.dto.mapper.CacheEpochMapper;
import com.example.nss.shared.dto.response.CacheEpochResponse;
import com.example.nss.shared.repository.CacheEpochRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CacheEpochService {
  private final CacheEpochRepository repository;
  private final CacheEpochMapper mapper;

  public void bump(String namespace) {
    if (!java.util.Set.of("posts", "bulletins", "institutional", "legal").contains(namespace))
      throw new IllegalArgumentException("namespace inválido");
    repository.increment(namespace);
  }

  public CacheEpochResponse current() {
    return mapper.toResponse(repository.current());
  }
}
