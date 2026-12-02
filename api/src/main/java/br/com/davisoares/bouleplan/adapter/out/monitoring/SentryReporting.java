package br.com.davisoares.bouleplan.adapter.out.monitoring;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.sentry.Sentry;
import io.sentry.SentryOptions;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import java.util.Optional;
import java.util.logging.Handler;
import java.util.logging.Logger;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/** Starts Sentry when a DSN is configured; with none, nothing is initialised or sent. */
@ApplicationScoped
public class SentryReporting {

  private final String dsn;
  private final String environment;
  private final String release;
  private Handler handler;

  /** Reads the Sentry settings. */
  public SentryReporting(
      @ConfigProperty(name = "bouleplan.sentry.dsn") Optional<String> dsn,
      @ConfigProperty(name = "bouleplan.sentry.environment") Optional<String> environment,
      @ConfigProperty(name = "bouleplan.sentry.release") Optional<String> release) {
    this.dsn = dsn.orElse("");
    this.environment = environment.orElse("");
    this.release = release.orElse("");
  }

  void start(@Observes StartupEvent event) {
    if (dsn.isBlank()) {
      return;
    }
    Sentry.init(options -> configure(options, dsn, environment, release));
    handler = new SentryLogHandler();
    Logger.getLogger("").addHandler(handler);
  }

  void stop(@Observes ShutdownEvent event) {
    if (handler != null) {
      Logger.getLogger("").removeHandler(handler);
      Sentry.close();
    }
  }

  static void configure(SentryOptions options, String dsn, String environment, String release) {
    options.setDsn(dsn);
    options.setEnvironment(environment.isBlank() ? "production" : environment);
    options.setRelease(release.isBlank() ? null : release);
    options.setSendDefaultPii(false);
    options.setTracesSampleRate(null);
    options.setMaxBreadcrumbs(0);
    options.setBeforeSend((event, hint) -> SentryScrubber.beforeSend(event));
  }
}
