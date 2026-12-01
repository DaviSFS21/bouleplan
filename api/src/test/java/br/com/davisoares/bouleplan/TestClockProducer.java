package br.com.davisoares.bouleplan;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;

/** Replaces the production clock with {@link TestClock}. */
public class TestClockProducer {

  /** The clock tests can pin. */
  @Produces
  @Singleton
  @Alternative
  @Priority(1)
  public Clock clock() {
    return TestClock.INSTANCE;
  }
}
