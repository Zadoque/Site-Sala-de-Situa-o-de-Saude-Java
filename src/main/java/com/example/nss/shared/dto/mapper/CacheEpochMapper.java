package com.example.nss.shared.dto.mapper;

import com.example.nss.shared.dto.response.CacheEpochResponse;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CacheEpochMapper {
  public CacheEpochResponse toResponse(Map<String, Long> epochs) {
    return new CacheEpochResponse(
        epochs.getOrDefault("posts", 0L),
        epochs.getOrDefault("bulletins", 0L),
        epochs.getOrDefault("institutional", 0L));
  }
}
