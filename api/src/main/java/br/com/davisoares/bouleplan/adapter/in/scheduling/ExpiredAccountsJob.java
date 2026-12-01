package br.com.davisoares.bouleplan.adapter.in.scheduling;

import br.com.davisoares.bouleplan.application.port.in.PurgeExpiredAccountsUseCase;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

/** Runs the purge of deleted accounts once a day. */
@ApplicationScoped
public class ExpiredAccountsJob {

  private static final Logger LOG = Logger.getLogger(ExpiredAccountsJob.class);

  private final PurgeExpiredAccountsUseCase purge;

  /** Wires the inbound port. */
  public ExpiredAccountsJob(PurgeExpiredAccountsUseCase purge) {
    this.purge = purge;
  }

  /** Daily at 03:17 UTC, when nobody is likely to be signing in. */
  @Scheduled(
      cron = "0 17 3 * * ?",
      timeZone = "UTC",
      concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
  void run() {
    int purged = purge.purge();
    LOG.infof("Purged %d accounts past their deletion grace", purged);
  }
}
