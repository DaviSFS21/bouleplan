package br.com.davisoares.bouleplan.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SessionMechanismTest {

  private final SessionAuthenticationMechanism mechanism =
      new SessionAuthenticationMechanism(token -> java.util.Optional.empty(), new ObjectMapper());

  @Test
  @DisplayName("the challenge is a 401 and the mechanism takes no credential types")
  void challenge() {
    assertThat(mechanism.getChallenge(null).await().indefinitely().status).isEqualTo(401);
    assertThat(mechanism.getCredentialTypes()).isEmpty();
  }
}
