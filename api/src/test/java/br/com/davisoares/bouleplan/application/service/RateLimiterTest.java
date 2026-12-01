package br.com.davisoares.bouleplan.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

  private static final Duration WINDOW_LENGTH = Duration.ofMinutes(15);

  private final MovingClock clock = new MovingClock();
  private final RateLimiter limiter = new RateLimiter(clock);

  /** A clock the test can move. */
  private static final class MovingClock extends Clock {

    private Instant now = Instant.parse("2026-12-01T10:00:00Z");

    void advance(Duration by) {
      now = now.plus(by);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  @Test
  @DisplayName("allows the limit and refuses the next hit")
  void limit() {
    for (int i = 0; i < 3; i++) {
      assertThat(limiter.tryAcquire("a", 3, WINDOW_LENGTH)).isTrue();
    }

    assertThat(limiter.tryAcquire("a", 3, WINDOW_LENGTH)).isFalse();
    assertThat(limiter.tryAcquire("b", 3, WINDOW_LENGTH)).isTrue();
  }

  @Test
  @DisplayName("hits leave the window and free the quota")
  void window() {
    limiter.tryAcquire("a", 1, WINDOW_LENGTH);
    clock.advance(Duration.ofMinutes(14));
    assertThat(limiter.tryAcquire("a", 1, WINDOW_LENGTH)).isFalse();

    clock.advance(Duration.ofMinutes(2));

    assertThat(limiter.tryAcquire("a", 1, WINDOW_LENGTH)).isTrue();
  }

  @Test
  @DisplayName("evictIdle forgets only keys whose hits all left the window")
  void evict() {
    limiter.tryAcquire("old", 1, WINDOW_LENGTH);
    clock.advance(Duration.ofMinutes(10));
    limiter.tryAcquire("recent", 1, WINDOW_LENGTH);
    clock.advance(Duration.ofMinutes(6));

    limiter.evictIdle();

    assertThat(limiter.tryAcquire("old", 1, WINDOW_LENGTH)).isTrue();
    assertThat(limiter.tryAcquire("recent", 1, WINDOW_LENGTH)).isFalse();
  }
}
