package br.com.davisoares.bouleplan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings("PMD.AvoidDuplicateLiterals") // inline values keep each case readable
class LoginTokenTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T10:00:00Z");
  private static final String EMAIL = "ana@example.test";

  private static LoginToken token() {
    return LoginToken.issue(EMAIL, "raw-token", "123456", NOW);
  }

  @Test
  @DisplayName("a token expires 15 minutes after it is issued")
  void expiry() {
    LoginToken token = token();

    assertThat(token.getExpiresAt()).isEqualTo(NOW.plusMinutes(15));
    assertThat(token.getEmail()).isEqualTo(EMAIL);
    assertThat(token.getAttempts()).isZero();
    assertThat(token.getUsedAt()).isNull();
    assertThat(token.getId()).isNull();
    assertThat(token.getCreatedAt()).isNull();
  }

  @Test
  @DisplayName("the link works once and not after the expiry")
  void link() {
    LoginToken token = token();

    assertThatThrownBy(() -> token.useByLink(NOW.plusMinutes(15)))
        .extracting("ruleCode")
        .isEqualTo("auth.code.expired");
    assertThatCode(() -> token.useByLink(NOW.plusMinutes(14))).doesNotThrowAnyException();
    assertThat(token.getUsedAt()).isEqualTo(NOW.plusMinutes(14));
    assertThatThrownBy(() -> token.useByLink(NOW.plusMinutes(14)))
        .extracting("ruleCode")
        .isEqualTo("auth.code.invalid");
  }

  @Test
  @DisplayName("a wrong code counts an attempt; five lock the token")
  void codeAttempts() {
    LoginToken token = token();

    for (int i = 0; i < 5; i++) {
      assertThatThrownBy(() -> token.useByCode("000000", NOW))
          .extracting("ruleCode")
          .isEqualTo("auth.code.invalid");
    }

    assertThat(token.getAttempts()).isEqualTo(5);
    assertThatThrownBy(() -> token.useByCode("123456", NOW))
        .extracting("ruleCode")
        .isEqualTo("auth.code.invalid");
    assertThatThrownBy(() -> token.useByLink(NOW))
        .extracting("ruleCode")
        .isEqualTo("auth.code.invalid");
  }

  @Test
  @DisplayName("the right code works once")
  void code() {
    LoginToken token = token();

    token.useByCode("123456", NOW);

    assertThat(token.getUsedAt()).isEqualTo(NOW);
    assertThatThrownBy(() -> token.useByCode("123456", NOW))
        .extracting("ruleCode")
        .isEqualTo("auth.code.invalid");
  }

  @Test
  @DisplayName("an expired token says expired for the code too")
  void codeExpired() {
    assertThatThrownBy(() -> token().useByCode("123456", NOW.plusHours(1)))
        .extracting("ruleCode")
        .isEqualTo("auth.code.expired");
  }

  @Test
  @DisplayName("invalidate voids an unused token and leaves a used one alone")
  void invalidate() {
    LoginToken unused = token();
    unused.invalidate(NOW.plusMinutes(1));
    LoginToken used = token();
    used.useByLink(NOW);
    used.invalidate(NOW.plusMinutes(1));

    assertThat(unused.getUsedAt()).isEqualTo(NOW.plusMinutes(1));
    assertThat(used.getUsedAt()).isEqualTo(NOW);
    assertThatThrownBy(() -> unused.useByLink(NOW))
        .extracting("ruleCode")
        .isEqualTo("auth.code.invalid");
  }

  @Test
  @DisplayName("the code hash depends on the email")
  void codeHashBoundToEmail() {
    assertThat(LoginToken.hashOf("a@example.test", "123456"))
        .isNotEqualTo(LoginToken.hashOf("b@example.test", "123456"));
  }
}
