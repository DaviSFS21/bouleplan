package br.com.davisoares.bouleplan.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SignInPolicyTest {

  /** Settings with only the sign-up rule filled in. */
  private record Settings(SignUpMode signup, Optional<List<String>> invitedEmails)
      implements AuthSettings {

    @Override
    public String appBaseUrl() {
      return "http://localhost:3000";
    }

    @Override
    public int startsPerEmail() {
      return 5;
    }

    @Override
    public int startsPerAddress() {
      return 20;
    }

    @Override
    public int verifiesPerAddress() {
      return 10;
    }
  }

  @Test
  @DisplayName("invite-only allows the listed emails, however they are written")
  void invited() {
    SignInPolicy policy =
        new SignInPolicy(
            new Settings(
                SignUpMode.INVITE,
                Optional.of(List.of(" Ana@Example.test ", "", "bruno@example.test"))));

    assertThat(policy.allowsSignUp("ana@example.test")).isTrue();
    assertThat(policy.allowsSignUp("bruno@example.test")).isTrue();
    assertThat(policy.allowsSignUp("carla@example.test")).isFalse();
    assertThat(policy.allowsSignUp("")).isFalse();
  }

  @Test
  @DisplayName("invite-only with no list allows nobody; open allows everybody")
  void modes() {
    assertThat(
            new SignInPolicy(new Settings(SignUpMode.INVITE, Optional.empty()))
                .allowsSignUp("a@b.test"))
        .isFalse();
    assertThat(
            new SignInPolicy(new Settings(SignUpMode.OPEN, Optional.empty()))
                .allowsSignUp("a@b.test"))
        .isTrue();
  }
}
