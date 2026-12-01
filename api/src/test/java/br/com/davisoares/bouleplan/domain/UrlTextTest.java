package br.com.davisoares.bouleplan.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UrlTextTest {

  @Test
  @DisplayName("trailing slashes are removed, and only trailing ones")
  void trailingSlashes() {
    assertThat(UrlText.withoutTrailingSlashes("https://app.test///")).isEqualTo("https://app.test");
    assertThat(UrlText.withoutTrailingSlashes("https://app.test/a/b"))
        .isEqualTo("https://app.test/a/b");
    assertThat(UrlText.withoutTrailingSlashes("///")).isEmpty();
    assertThat(UrlText.withoutTrailingSlashes("")).isEmpty();
  }

  @Test
  @DisplayName("an http or https scheme is removed, another text is kept")
  void scheme() {
    assertThat(UrlText.withoutScheme("https://accounts.google.com"))
        .isEqualTo("accounts.google.com");
    assertThat(UrlText.withoutScheme("http://localhost:9099")).isEqualTo("localhost:9099");
    assertThat(UrlText.withoutScheme("ftp://host")).isEqualTo("ftp://host");
    assertThat(UrlText.withoutScheme("host")).isEqualTo("host");
    assertThat(UrlText.withoutScheme("")).isEmpty();
  }

  @Test
  @DisplayName("pathological inputs of 50 000 characters finish at once")
  void longInputsAreFast() {
    String slashes = "a" + "/".repeat(50_000) + "b";
    String colons = "http".repeat(12_500) + "://" + "x".repeat(10);

    assertThat(
            org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
                Duration.ofSeconds(1), () -> UrlText.withoutTrailingSlashes(slashes)))
        .isEqualTo(slashes);
    assertThat(
            org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
                Duration.ofSeconds(1), () -> UrlText.withoutScheme(colons)))
        .isEqualTo(colons);
  }
}
