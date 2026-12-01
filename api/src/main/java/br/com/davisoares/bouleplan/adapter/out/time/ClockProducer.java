package br.com.davisoares.bouleplan.adapter.out.time;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;

/** The clock every service reads, so tests can fix the time. */
public class ClockProducer {

  /** The system clock in UTC. */
  @Produces
  @Singleton
  public Clock clock() {
    return Clock.systemUTC();
  }
}
