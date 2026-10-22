package com.almeda.optical.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {
  @Test
  void storesOnlySaltedHashAndVerifiesPassword() {
    String password = "not-a-real-password-123";
    String encoded = PasswordHasher.hash(password);

    assertNotEquals(password, encoded);
    assertTrue(PasswordHasher.isEncoded(encoded));
    assertTrue(PasswordHasher.matches(password, encoded));
    assertFalse(PasswordHasher.matches("incorrect-password", encoded));
  }

  @Test
  void verifiesLegacyPlainTextForOneTimeUpgrade() {
    assertTrue(PasswordHasher.matches("legacy-secret", "legacy-secret"));
    assertFalse(PasswordHasher.matches("wrong-secret", "legacy-secret"));
  }
}
