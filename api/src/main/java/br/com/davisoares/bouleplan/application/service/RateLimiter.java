package br.com.davisoares.bouleplan.application.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** In-memory sliding-window limits; enough for one instance. */
@ApplicationScoped
class RateLimiter {

  private final Clock clock;
  private final Map<String, Hits> hits = new ConcurrentHashMap<>();

  private record Hits(Duration window, List<Instant> times) {}

  RateLimiter(Clock clock) {
    this.clock = clock;
  }

  /** Counts a hit on the key; false when {@code limit} hits already happened within the window. */
  boolean tryAcquire(String key, int limit, Duration window) {
    Instant now = clock.instant();
    Instant cutoff = now.minus(window);
    AtomicBoolean allowed = new AtomicBoolean();
    hits.compute(
        key,
        (name, old) -> {
          List<Instant> kept = new ArrayList<>();
          if (old != null) {
            old.times().stream().filter(time -> time.isAfter(cutoff)).forEach(kept::add);
          }
          if (kept.size() < limit) {
            kept.add(now);
            allowed.set(true);
          }
          return new Hits(window, kept);
        });
    return allowed.get();
  }

  /** Forgets the keys whose hits have all left their window. */
  void evictIdle() {
    Instant now = clock.instant();
    hits.entrySet()
        .removeIf(entry ->
            entry.getValue().times().stream()
                .noneMatch(time -> time.isAfter(now.minus(entry.getValue().window()))));
  }
}
