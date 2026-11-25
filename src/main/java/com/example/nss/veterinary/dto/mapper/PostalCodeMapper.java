package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.PostalCodeResponse;
import org.springframework.stereotype.Component;

@Component
public class PostalCodeMapper {
  public PostalCodeResponse toResponse(
      String postalCode,
      String street,
      String neighborhood,
      String city,
      String state,
      String source) {
    return new PostalCodeResponse(postalCode, street, neighborhood, city, state, source);
  }
}
