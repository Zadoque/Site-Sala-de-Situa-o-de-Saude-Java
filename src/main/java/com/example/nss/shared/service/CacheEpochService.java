package com.example.nss.shared.service;

import com.example.nss.shared.repository.CacheEpochRepository;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CacheEpochService {
  private final CacheEpochRepository repository;

  public void bump(String namespace) {
    if (!java.util.Set.of("posts", "bulletins", "institutional", "legal").contains(namespace))
      throw new IllegalArgumentException("namespace inválido");
    repository.increment(namespace);
  }

  public Map<String, Long> current() {
    return repository.current();
  }
}
