package com.example.nss.shared.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class OutboxPayloadCrypto {
  private static final SecureRandom RANDOM = new SecureRandom();

  private OutboxPayloadCrypto() {}

  public static String encrypt(String secret, String plaintext) {
    try {
      byte[] iv = new byte[12];
      RANDOM.nextBytes(iv);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, key(secret), new GCMParameterSpec(128, iv));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(iv)
          + "."
          + Base64.getUrlEncoder()
              .withoutPadding()
              .encodeToString(cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException("não foi possível proteger payload do outbox", e);
    }
  }

  public static String decrypt(String secret, String protectedValue) {
    try {
      String[] parts = protectedValue.split("\\.", 2);
      if (parts.length != 2) throw new IllegalArgumentException("payload protegido inválido");
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(
          Cipher.DECRYPT_MODE,
          key(secret),
          new GCMParameterSpec(128, Base64.getUrlDecoder().decode(parts[0])));
      return new String(
          cipher.doFinal(Base64.getUrlDecoder().decode(parts[1])), StandardCharsets.UTF_8);
    } catch (Exception e) {
      throw new IllegalStateException("não foi possível abrir payload do outbox", e);
    }
  }

  private static SecretKeySpec key(String secret) throws Exception {
    if (secret == null || secret.isBlank())
      throw new IllegalArgumentException("chave do outbox não configurada");
    return new SecretKeySpec(
        MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)),
        "AES");
  }
}
