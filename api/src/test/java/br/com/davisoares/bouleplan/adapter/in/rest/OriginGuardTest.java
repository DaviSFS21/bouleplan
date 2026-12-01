package br.com.davisoares.bouleplan.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OriginGuardTest {

  @Test
  @DisplayName("an origin with the default port equals the same without it")
  void defaultPortsAreEqual() {
    assertThat(OriginGuard.originOf("https://app.test:443"))
        .isEqualTo(OriginGuard.originOf("https://APP.test"))
        .isEqualTo(OriginGuard.originOf("https://app.test/"));
    assertThat(OriginGuard.originOf("http://app.test:80"))
        .isEqualTo(OriginGuard.originOf("http://app.test"));
  }

  @Test
  @DisplayName("another scheme, host or port is another origin; junk has none")
  void differentOrigins() {
    assertThat(OriginGuard.originOf("https://app.test"))
        .isNotEqualTo(OriginGuard.originOf("http://app.test"))
        .isNotEqualTo(OriginGuard.originOf("https://other.test"))
        .isNotEqualTo(OriginGuard.originOf("https://app.test:8443"));
    assertThat(OriginGuard.originOf("null")).isEmpty();
    assertThat(OriginGuard.originOf("::")).isEmpty();
  }
}
