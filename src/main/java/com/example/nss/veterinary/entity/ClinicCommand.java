package com.example.nss.veterinary.entity;

public record ClinicCommand(
    String name,
    String municipalityIbge,
    String postalCode,
    String address,
    String cnpj,
    String source) {}
