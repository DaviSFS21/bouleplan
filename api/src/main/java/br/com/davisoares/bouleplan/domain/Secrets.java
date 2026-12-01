package br.com.davisoares.bouleplan.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/** Random secrets and their one-way hashes; only hashes are ever stored. */
public final class Secrets {

  private static final SecureRandom RANDOM = new SecureRandom();
  private static final int TOKEN_BYTES = 32;
  private static final int CODE_BOUND = 1_000_000;

  private Secrets() {}

  /** An opaque URL-safe token of 256 bits. */
  public static String newToken() {
    byte[] bytes = new byte[TOKEN_BYTES];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /** A six-digit code, zero padded. */
  public static String newCode() {
    return String.format("%06d", RANDOM.nextInt(CODE_BOUND));
  }

  /** SHA-256 of the text, as stored in the database. */
  public static byte[] sha256(String value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is always available", e);
    }
  }

  /** Compares two hashes without leaking where they differ. */
  public static boolean sameHash(byte[] left, byte[] right) {
    return MessageDigest.isEqual(left, right);
  }
}
