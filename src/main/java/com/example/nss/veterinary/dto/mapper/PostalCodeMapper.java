package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.PostalCodeResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.BeanMapping;
import org.mapstruct.NullValueMappingStrategy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface PostalCodeMapper {
  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  PostalCodeResponse toResponse(
      String postalCode, String street, String neighborhood, String city, String state, String source);
}
