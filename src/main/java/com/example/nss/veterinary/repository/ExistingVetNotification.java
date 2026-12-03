package com.example.nss.veterinary.repository;

import java.time.LocalDate;
import java.util.UUID;

public record ExistingVetNotification(
    VetNotificationRow row,
    UUID clinicId,
    int speciesCode,
    String sexCode,
    int castrationCode,
    int ageBandCode,
    String breedName,
    Boolean mixedBreed,
    LocalDate notificationDate,
    String ageUnknownReason,
    String territoryBasis,
    String notificationMunicipalityIbge,
    String municipalityIbge,
    String neighborhoodId,
    long submittedBy) {}
