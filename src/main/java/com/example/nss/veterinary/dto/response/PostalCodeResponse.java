package com.example.nss.veterinary.dto.response;

public record PostalCodeResponse(
    String postalCode,
    String street,
    String neighborhood,
    String city,
    String state,
    String source) {}
