package com.example.nss.veterinary.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record VetNotificationInput(@NotNull UUID clinicId, LocalDate notificationDate, @NotNull Integer speciesCode,
    @NotNull @Pattern(regexp = "M|F|i") String sexCode, @NotNull Integer castrationCode,
    BigDecimal ageValue, @NotNull @Pattern(regexp = "YEARS|MONTHS|UNKNOWN") String ageUnit,
    String ageUnknownReason, String breedName, boolean mixedBreed,
    @Pattern(regexp = "[0-9]{7}") String residenceMunicipalityIbge, String residenceTerritoryCode,
    String residenceTerritorySource, @AssertTrue boolean sourceDeclaration) {}
