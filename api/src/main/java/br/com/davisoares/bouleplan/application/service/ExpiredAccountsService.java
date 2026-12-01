package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.in.PurgeExpiredAccountsUseCase;
import br.com.davisoares.bouleplan.domain.AppUser;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/** Housekeeping: accounts past their deletion grace, expired sessions, old sign-in tokens. */
@ApplicationScoped
public class ExpiredAccountsService implements PurgeExpiredAccountsUseCase {

  private static final Logger LOG = Logger.getLogger(ExpiredAccountsService.class);

  private final AccountPurger purger;
  private final Clock clock;

  /** Wires the purger and the clock. */
  ExpiredAccountsService(AccountPurger purger, Clock clock) {
    this.purger = purger;
    this.clock = clock;
  }

  @Override
  @SuppressWarnings("PMD.AvoidCatchingGenericException") // one bad account must not stop the rest
  public int purge() {
    OffsetDateTime now = OffsetDateTime.now(clock);
    OffsetDateTime cutoff = now.minus(AppUser.DELETION_GRACE);
    int purged = 0;
    for (UUID id : purger.dueIds(cutoff)) {
      try {
        Optional<String> email = purger.purgeIfDue(id, cutoff);
        email.ifPresent(purger::forgetTokens);
        purged += email.isPresent() ? 1 : 0;
      } catch (RuntimeException e) {
        LOG.errorf(e, "Purging account %s failed; it stays for the next run", id);
      }
    }
    purger.expire(now);
    return purged;
  }
}
