package com.example.nss.shared.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class OutboxPayloadCryptoTest {
  @Test
  void roundTripsWithoutPersistingPlaintext() {
    String plaintext = "one-time-secret";
    String protectedValue = OutboxPayloadCrypto.encrypt("test-secret", plaintext);

    assertEquals(plaintext, OutboxPayloadCrypto.decrypt("test-secret", protectedValue));
    assertNotEquals(plaintext, protectedValue);
    assertNotEquals(protectedValue, OutboxPayloadCrypto.encrypt("test-secret", plaintext));
  }
}
