package com.example.nss.shared.dto.mapper;

import com.example.nss.shared.dto.response.CacheEpochResponse;
import java.util.Map;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface CacheEpochMapper {
  default CacheEpochResponse toResponse(Map<String, Long> epochs) {
    return mapEpochs(Objects.requireNonNull(epochs));
  }

  @Mapping(target = "posts", expression = "java(epochs.getOrDefault(\"posts\", 0L))")
  @Mapping(target = "bulletins", expression = "java(epochs.getOrDefault(\"bulletins\", 0L))")
  @Mapping(
      target = "institutional",
      expression = "java(epochs.getOrDefault(\"institutional\", 0L))")
  CacheEpochResponse mapEpochs(Map<String, Long> epochs);
}
