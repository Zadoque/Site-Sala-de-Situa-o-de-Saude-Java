package com.example.nss.analytics.dto.request;

public record EpidemiologyFilterRequest(
    String disease,
    Integer year,
    Integer month,
    String sex,
    String ageBand,
    String municipalityCode,
    String districtCode,
    String ufCode,
    String regionCode) {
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
