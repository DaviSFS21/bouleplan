package br.com.davisoares.bouleplan.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UserIdentityTest {

  @Test
  @DisplayName("a Google identity keeps the user and the subject")
  void google() {
    UUID user = UUID.randomUUID();

    UserIdentity identity = UserIdentity.ofGoogle(user, "sub-1");

    assertThat(identity.getUserId()).isEqualTo(user);
    assertThat(identity.getProvider()).isEqualTo("google");
    assertThat(identity.getSubject()).isEqualTo("sub-1");
    assertThat(identity.getId()).isNull();
    assertThat(identity.getCreatedAt()).isNull();
  }
}
