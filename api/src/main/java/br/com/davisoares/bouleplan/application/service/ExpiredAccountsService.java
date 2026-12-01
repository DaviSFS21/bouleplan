package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.in.PurgeExpiredAccountsUseCase;
import br.com.davisoares.bouleplan.application.port.out.LoginTokenRepository;
import br.com.davisoares.bouleplan.application.port.out.SessionRepository;
import br.com.davisoares.bouleplan.application.port.out.UserDataPurge;
import br.com.davisoares.bouleplan.application.port.out.UserLock;
import br.com.davisoares.bouleplan.application.port.out.UserRepository;
import br.com.davisoares.bouleplan.domain.AppUser;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Housekeeping: accounts past their deletion grace, expired sessions, old sign-in tokens. */
@ApplicationScoped
public class ExpiredAccountsService implements PurgeExpiredAccountsUseCase {

  private static final Duration TOKEN_RETENTION = Duration.ofDays(1);

  private final UserRepository users;
  private final SessionRepository sessions;
  private final LoginTokenRepository tokens;
  private final UserDataPurge dataPurge;
  private final UserLock userLock;
  private final RateLimiter limiter;
  private final Clock clock;

  /** Wires the outbound ports. */
  ExpiredAccountsService(
      UserRepository users,
      SessionRepository sessions,
      LoginTokenRepository tokens,
      UserDataPurge dataPurge,
      UserLock userLock,
      RateLimiter limiter,
      Clock clock) {
    this.users = users;
    this.sessions = sessions;
    this.tokens = tokens;
    this.dataPurge = dataPurge;
    this.userLock = userLock;
    this.limiter = limiter;
    this.clock = clock;
  }

  @Override
  @Transactional
  public int purge() {
    OffsetDateTime now = OffsetDateTime.now(clock);
    OffsetDateTime cutoff = now.minus(AppUser.DELETION_GRACE);
    int purged = 0;
    for (UUID id : users.findIdsDeletionRequestedBefore(cutoff)) {
      userLock.lock(id);
      // A sign-in may have cancelled the deletion since the ids were read.
      if (users.findAccount(id).map(user -> isDue(user, cutoff)).orElse(false)) {
        dataPurge.purge(id);
        purged++;
      }
    }
    sessions.deleteExpired(now);
    tokens.deleteCreatedBefore(now.minus(TOKEN_RETENTION));
    limiter.evictIdle();
    return purged;
  }

  private static boolean isDue(AppUser user, OffsetDateTime cutoff) {
    return user.getDeletionRequestedAt() != null && user.getDeletionRequestedAt().isBefore(cutoff);
  }
}
