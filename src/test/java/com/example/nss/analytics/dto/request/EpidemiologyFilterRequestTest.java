package com.example.nss.analytics.dto.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class EpidemiologyFilterRequestTest {
  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void optionalFilterValuesMayRemainNull() {
    var request =
        new EpidemiologyFilterRequest(null, null, null, null, null, null, null, null, null);

    assertTrue(validator.validate(request).isEmpty());
  }

  @Test
  void validatesParameterRangesAndCodesWithoutRejectingNulls() {
    assertViolation(
        new EpidemiologyFilterRequest("DENG", null, 13, null, null, null, null),
        "Parâmetro month deve estar entre 1 e 12");
    assertViolation(
        new EpidemiologyFilterRequest("DENG", 0, null, null, null, null, null),
        "Parâmetro year deve ser inteiro positivo");
    assertViolation(
        new EpidemiologyFilterRequest("DENG", null, null, "I", null, null, null),
        "Parâmetro sex deve ser M ou F");
    assertViolation(
        new EpidemiologyFilterRequest("DENG", null, null, null, "UNKNOWN", null, null),
        "Parâmetro ageBand inválido");
    assertViolation(
        new EpidemiologyFilterRequest(" ", null, null, null, null, null, null),
        "Parâmetro disease inválido");
    assertViolation(
        new EpidemiologyFilterRequest("DENG", null, null, null, null, "x", null),
        "Parâmetro municipalityCode inválido");
    assertViolation(
        new EpidemiologyFilterRequest("DENG", null, null, null, null, null, " "),
        "Parâmetro districtCode inválido");
    assertViolation(
        new EpidemiologyFilterRequest("DENG", null, null, null, null, null, null, "3", null),
        "Parâmetro ufCode inválido");
    assertViolation(
        new EpidemiologyFilterRequest("DENG", null, null, null, null, null, null, null, "SUDESTE"),
        "Parâmetro regionCode inválido");
  }

  @Test
  void metadataAllowedValuesShareTheRequestConstraints() {
    assertEquals(Set.of("M", "F"), Set.copyOf(EpidemiologyFilterRequest.SEXES));
    assertEquals(
        Set.of(
            "LT1", "01_04", "05_09", "10_14", "15_19", "20_39", "40_59", "60_64", "65_69", "70_74",
            "75_79", "80_PLUS"),
        Set.copyOf(EpidemiologyFilterRequest.AGE_BANDS));
    assertEquals(
        Set.of("N", "NE", "CO", "SE", "S"), Set.copyOf(EpidemiologyFilterRequest.REGION_CODES));
  }

  private void assertViolation(EpidemiologyFilterRequest request, String message) {
    assertEquals(
        Set.of(message),
        validator.validate(request).stream().map(v -> v.getMessage()).collect(Collectors.toSet()));
  }
}
