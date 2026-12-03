package com.example.nss.shared.service;

import com.example.nss.shared.exception.ServiceFailure;

public final class PublicationPrecondition {
  private PublicationPrecondition() {}

  public static void check(String ifMatch, String fingerprint) {
    if (ifMatch == null || ifMatch.isBlank()) {
      throw new IllegalArgumentException("If-Match deve identificar a publicação consultada");
    }
    String token = ifMatch.trim();
    if (!token.equals(fingerprint) && !token.equals("\"" + fingerprint + "\"")) {
      throw new ServiceFailure(
          ServiceFailure.Kind.STATE_CONFLICT,
          "A publicação foi alterada; atualize a consulta antes de exportar");
    }
  }
}
