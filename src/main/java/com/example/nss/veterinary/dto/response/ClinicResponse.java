package com.example.nss.veterinary.dto.response;

import java.util.UUID;

public record ClinicResponse(
    UUID id, String name, String municipalityIbge, String status, String address, long version) {}
