package com.almeda.optical.service;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

public final class PasswordHasher {
  private static final int ITERATIONS = 210_000;
  private static final int KEY_BITS = 256;
  private static final SecureRandom RANDOM = new SecureRandom();

  private PasswordHasher() {}

  public static String hash(String password) {
    byte[] salt = new byte[16];
    RANDOM.nextBytes(salt);
    return "pbkdf2$" + ITERATIONS + "$" + Base64.getEncoder().encodeToString(salt) + "$"
        + Base64.getEncoder().encodeToString(derive(password, salt, ITERATIONS));
  }

  public static boolean isEncoded(String value) {
    return value != null && value.startsWith("pbkdf2$");
  }

  public static boolean matches(String password, String storedValue) {
    if (password == null || storedValue == null) return false;
    if (!isEncoded(storedValue)) return MessageDigest.isEqual(
        password.getBytes(java.nio.charset.StandardCharsets.UTF_8),
        storedValue.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    try {
      String[] parts = storedValue.split("\\$", -1);
      if (parts.length != 4) return false;
      int iterations = Integer.parseInt(parts[1]);
      if (iterations < 100_000 || iterations > 1_000_000) return false;
      byte[] salt = Base64.getDecoder().decode(parts[2]);
      byte[] expected = Base64.getDecoder().decode(parts[3]);
      byte[] actual = derive(password, salt, iterations);
      return MessageDigest.isEqual(expected, actual);
    } catch (IllegalArgumentException exception) {
      return false;
    }
  }

  private static byte[] derive(String password, byte[] salt, int iterations) {
    PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    } catch (Exception exception) {
      throw new IllegalStateException("Password hashing is unavailable.", exception);
    } finally {
      spec.clearPassword();
    }
  }
}
