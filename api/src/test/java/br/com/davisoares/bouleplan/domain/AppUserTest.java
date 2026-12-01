package br.com.davisoares.bouleplan.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings("PMD.AvoidDuplicateLiterals") // inline values keep each case readable
class AppUserTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T10:00:00Z");

  @Test
  @DisplayName("emails are trimmed and lowercased")
  void normalizesEmail() {
    assertThat(AppUser.normalizeEmail("  Ana.Silva@Example.TEST "))
        .isEqualTo("ana.silva@example.test");
  }

  @Test
  @DisplayName("text that cannot be an address is refused")
  void refusesBadEmails() {
    for (String bad :
        new String[] {
          null,
          "",
          " ",
          "ana",
          "@example.test",
          "ana@",
          "a@b@c",
          "a b@c.test",
          "a\n@c.test",
          "a".repeat(250) + "@b.test"
        }) {
      assertThatThrownBy(() -> AppUser.normalizeEmail(bad))
          .isInstanceOf(InvalidAccountException.class)
          .extracting("ruleCode")
          .isEqualTo("auth.email.invalid");
    }
  }

  @Test
  @DisplayName("a new account takes the preferred name, trimmed, and is verified")
  void signUpWithName() {
    AppUser user = AppUser.signUp("Ana@Example.test", "  Ana Silva ", NOW);

    assertThat(user.getEmail()).isEqualTo("ana@example.test");
    assertThat(user.getName()).isEqualTo("Ana Silva");
    assertThat(user.getEmailVerifiedAt()).isEqualTo(NOW);
    assertThat(user.getDeletionRequestedAt()).isNull();
  }

  @Test
  @DisplayName("without a usable name, the account is named after the part before the @")
  void signUpWithoutName() {
    assertThat(AppUser.signUp("ana.silva@example.test", null, NOW).getName())
        .isEqualTo("ana.silva");
    assertThat(AppUser.signUp("ana@example.test", "  ", NOW).getName()).isEqualTo("ana");
    assertThat(AppUser.signUp("ana@example.test", "a".repeat(121), NOW).getName()).isEqualTo("ana");
    assertThat(AppUser.signUp("b".repeat(130) + "@example.test", null, NOW).getName()).hasSize(120);
  }

  @Test
  @DisplayName("rename trims and validates 1 to 120 characters")
  void rename() {
    AppUser user = AppUser.signUp("ana@example.test", null, NOW);

    user.rename("  Ana  ");
    assertThat(user.getName()).isEqualTo("Ana");
    user.rename("a".repeat(120));

    assertThatThrownBy(() -> user.rename(" "))
        .extracting("ruleCode")
        .isEqualTo("account.name.blank");
    assertThatThrownBy(() -> user.rename(null))
        .extracting("ruleCode")
        .isEqualTo("account.name.blank");
    assertThatThrownBy(() -> user.rename("a".repeat(121)))
        .extracting("ruleCode")
        .isEqualTo("account.name.too-long");
    assertThatThrownBy(() -> user.rename("a\u0007"))
        .extracting("ruleCode")
        .isEqualTo("account.name.invalid-characters");
  }

  @Test
  @DisplayName("verifyEmail keeps the first stamp")
  void verifyKeepsFirst() {
    AppUser user = AppUser.signUp("ana@example.test", null, NOW);

    user.verifyEmail(NOW.plusDays(1));

    assertThat(user.getEmailVerifiedAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("deletion is requested and cancelled")
  void deletion() {
    AppUser user = AppUser.signUp("ana@example.test", null, NOW);

    user.requestDeletion(NOW);
    assertThat(user.getDeletionRequestedAt()).isEqualTo(NOW);
    user.cancelDeletion();

    assertThat(user.getDeletionRequestedAt()).isNull();
    assertThat(user.getTermsAcceptedAt()).isNull();
    assertThat(user.getTermsVersion()).isNull();
    assertThat(user.getId()).isNull();
    assertThat(user.getCreatedAt()).isNull();
    assertThat(user.getUpdatedAt()).isNull();
  }

  @Test
  @DisplayName("a 50 000 character email is refused at once")
  void longEmailIsRefusedFast() {
    String huge = "a".repeat(50_000) + "@" + "b".repeat(50_000);

    org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
        java.time.Duration.ofSeconds(1),
        () ->
            assertThatThrownBy(() -> AppUser.normalizeEmail(huge))
                .isInstanceOf(InvalidAccountException.class));
  }
}
