package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.PostalCodeResponse;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.NullValueMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface PostalCodeMapper {
  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  PostalCodeResponse toResponse(
      String postalCode,
      String street,
      String neighborhood,
      String city,
      String state,
      String source);
}
