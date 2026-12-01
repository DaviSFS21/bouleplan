package br.com.davisoares.bouleplan;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

/** The clock of the tests: the system clock until a test pins it, and again after it resets. */
public final class TestClock extends Clock {

  static final TestClock INSTANCE = new TestClock();

  private final AtomicReference<Instant> pinned = new AtomicReference<>();

  private TestClock() {
    super();
  }

  /** Pins the time to the instant. */
  public static void pin(Instant instant) {
    INSTANCE.pinned.set(instant);
  }

  /** Goes back to the system clock. */
  public static void reset() {
    INSTANCE.pinned.set(null);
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
    Instant fixed = pinned.get();
    return fixed == null ? Instant.now() : fixed;
  }
}
