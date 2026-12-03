package com.example.nss.veterinary.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record VetNotificationRequest(
    @NotNull UUID clinicId,
    @PastOrPresent LocalDate notificationDate,
    @NotNull @Min(0) @Max(2) Integer speciesCode,
    @NotNull @Pattern(regexp = "M|F|i") String sexCode,
    @NotNull @Min(0) @Max(2) Integer castrationCode,
    BigDecimal ageValue,
    @NotNull @Pattern(regexp = "YEARS|MONTHS|UNKNOWN") String ageUnit,
    @Size(max = 80) String ageUnknownReason,
    @Size(max = 150) String breedName,
    boolean mixedBreed,
    @Pattern(regexp = "[0-9]{7}") String notificationMunicipalityIbge,
    @Pattern(regexp = "[0-9]{7}") String residenceMunicipalityIbge,
    @Size(max = 100) String residenceTerritoryCode,
    String residenceTerritorySource,
    @AssertTrue boolean sourceDeclaration) {}
