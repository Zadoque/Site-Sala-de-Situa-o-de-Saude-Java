package com.example.nss.shared.service;

public final class CsvCellEncoder {
  private CsvCellEncoder() {}

  public static String encode(String value) {
    String normalized = value == null ? "" : value.trim();
    if (!normalized.isEmpty() && "=+-@".indexOf(normalized.charAt(0)) >= 0)
      normalized = "'" + normalized;
    if (normalized.indexOf(',') >= 0
        || normalized.indexOf('"') >= 0
        || normalized.indexOf('\r') >= 0
        || normalized.indexOf('\n') >= 0) {
      return '"' + normalized.replace("\"", "\"\"") + '"';
    }
    return normalized;
  }
}
