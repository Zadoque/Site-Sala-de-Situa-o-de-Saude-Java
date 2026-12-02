package com.example.nss.analytics.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record EpidemiologyFilterRequest(
    @Pattern(regexp = "(?Us).*\\S.*", message = "Parâmetro disease inválido") String disease,
    @Positive(message = "Parâmetro year deve ser inteiro positivo") Integer year,
    @Min(value = 1, message = "Parâmetro month deve estar entre 1 e 12")
        @Max(value = 12, message = "Parâmetro month deve estar entre 1 e 12")
        Integer month,
    @Pattern(regexp = "^(?:" + SEX_CODE_VALUES + ")$", message = "Parâmetro sex deve ser M ou F")
        String sex,
    @Pattern(regexp = "^(?:" + AGE_BAND_VALUES + ")$", message = "Parâmetro ageBand inválido")
        String ageBand,
    @Pattern(regexp = "^\\d{7}$", message = "Parâmetro municipalityCode inválido")
        String municipalityCode,
    @Pattern(regexp = "(?Us).*\\S.*", message = "Parâmetro districtCode inválido")
        String districtCode,
    @Pattern(regexp = "^\\d{2}$", message = "Parâmetro ufCode inválido") String ufCode,
    @Pattern(regexp = "^(?:" + REGION_CODE_VALUES + ")$", message = "Parâmetro regionCode inválido")
        String regionCode) {
  public static final String SEX_CODE_VALUES = "M|F";
  public static final String AGE_BAND_VALUES =
      "LT1|01_04|05_09|10_14|15_19|20_39|40_59|60_64|65_69|70_74|75_79|80_PLUS";
  public static final String REGION_CODE_VALUES = "N|NE|CO|SE|S";
  public static final List<String> SEXES = List.of(SEX_CODE_VALUES.split("\\|"));
  public static final List<String> AGE_BANDS = List.of(AGE_BAND_VALUES.split("\\|"));
  public static final List<String> REGION_CODES = List.of(REGION_CODE_VALUES.split("\\|"));

  public EpidemiologyFilterRequest(
      String disease,
      Integer year,
      Integer month,
      String sex,
      String ageBand,
      String municipalityCode,
      String districtCode) {
    this(disease, year, month, sex, ageBand, municipalityCode, districtCode, null, null);
  }

}
