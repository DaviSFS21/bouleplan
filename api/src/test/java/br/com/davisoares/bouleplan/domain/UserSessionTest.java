package br.com.davisoares.bouleplan.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UserSessionTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T10:00:00Z");

  private static UserSession session() {
    return UserSession.open(UUID.randomUUID(), Secrets.sha256("t"), NOW);
  }

  @Test
  @DisplayName("a session lives 30 days")
  void lifetime() {
    UserSession session = session();

    assertThat(session.getExpiresAt()).isEqualTo(NOW.plusDays(30));
    assertThat(session.getLastSeenAt()).isEqualTo(NOW);
    assertThat(session.isValidAt(NOW.plusDays(30).minusSeconds(1))).isTrue();
    assertThat(session.isValidAt(NOW.plusDays(30))).isFalse();
    assertThat(session.getId()).isNull();
    assertThat(session.getUserId()).isNotNull();
    assertThat(session.getCreatedAt()).isNull();
  }

  @Test
  @DisplayName("renew slides the expiry at most once an hour")
  void renewOncePerHour() {
    UserSession session = session();

    assertThat(session.renew(NOW.plusMinutes(59))).isFalse();
    assertThat(session.getExpiresAt()).isEqualTo(NOW.plusDays(30));
    assertThat(session.renew(NOW.plusHours(1))).isTrue();

    assertThat(session.getLastSeenAt()).isEqualTo(NOW.plusHours(1));
    assertThat(session.getExpiresAt()).isEqualTo(NOW.plusHours(1).plusDays(30));
  }
}
