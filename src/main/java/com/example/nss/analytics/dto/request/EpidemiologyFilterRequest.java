package com.example.nss.analytics.dto.request;

import com.example.nss.analytics.entity.EpidemiologyFilter;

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

  public EpidemiologyFilter toFilter() {
    return new EpidemiologyFilter(
        disease, year, month, sex, ageBand, municipalityCode, districtCode, ufCode, regionCode);
  }
}
