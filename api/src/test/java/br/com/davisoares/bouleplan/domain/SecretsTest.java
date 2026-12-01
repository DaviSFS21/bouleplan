package br.com.davisoares.bouleplan.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings("PMD.AvoidDuplicateLiterals") // inline values keep each case readable
class SecretsTest {

  @Test
  @DisplayName("a token is 256 random bits in URL-safe text")
  void token() {
    String token = Secrets.newToken();

    assertThat(token).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(Secrets.newToken());
  }

  @Test
  @DisplayName("a code has six digits")
  void code() {
    for (int i = 0; i < 50; i++) {
      assertThat(Secrets.newCode()).matches("\\d{6}");
    }
  }

  @Test
  @DisplayName("the hash is SHA-256 and compares in constant time")
  void hash() {
    assertThat(Secrets.sha256("abc")).hasSize(32);
    assertThat(Secrets.sameHash(Secrets.sha256("abc"), Secrets.sha256("abc"))).isTrue();
    assertThat(Secrets.sameHash(Secrets.sha256("abc"), Secrets.sha256("abd"))).isFalse();
  }
}
