package com.example.nss.veterinary.entity;

import java.util.UUID;

public record ClinicView(
    UUID id, String name, String municipalityIbge, String status, String address, long version) {}
