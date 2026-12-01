package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.out.LoginTokenRepository;
import br.com.davisoares.bouleplan.application.port.out.SessionRepository;
import br.com.davisoares.bouleplan.application.port.out.UserDataPurge;
import br.com.davisoares.bouleplan.application.port.out.UserLock;
import br.com.davisoares.bouleplan.application.port.out.UserRepository;
import br.com.davisoares.bouleplan.domain.AppUser;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Deletes one account per transaction, so one failure does not undo the others. */
@ApplicationScoped
class AccountPurger {

  private static final Duration TOKEN_RETENTION = Duration.ofDays(1);

  private final UserRepository users;
  private final UserDataPurge dataPurge;
  private final UserLock userLock;
  private final SessionRepository sessions;
  private final LoginTokenRepository tokens;
  private final RateLimiter limiter;

  AccountPurger(
      UserRepository users,
      UserDataPurge dataPurge,
      UserLock userLock,
      SessionRepository sessions,
      LoginTokenRepository tokens,
      RateLimiter limiter) {
    this.users = users;
    this.dataPurge = dataPurge;
    this.userLock = userLock;
    this.sessions = sessions;
    this.tokens = tokens;
    this.limiter = limiter;
  }

  /** Ids of the accounts whose deletion was requested before the cutoff. */
  @Transactional
  List<UUID> dueIds(OffsetDateTime cutoff) {
    return users.findIdsDeletionRequestedBefore(cutoff);
  }

  /** Drops expired sessions and old sign-in tokens, and forgets idle rate-limit keys. */
  @Transactional
  void expire(OffsetDateTime now) {
    sessions.deleteExpired(now);
    tokens.deleteCreatedBefore(now.minus(TOKEN_RETENTION));
    limiter.evictIdle();
  }

  /**
   * Purges the account if its deletion is still due once it is locked; returns its email when it
   * did. The sign-in tokens go in {@link #forgetTokens}, after the commit: a sign-in locks its
   * token first and the user second, so deleting tokens while holding the user would deadlock.
   */
  @Transactional(TxType.REQUIRES_NEW)
  Optional<String> purgeIfDue(UUID id, OffsetDateTime cutoff) {
    userLock.lock(id);
    // A sign-in may have cancelled the deletion since the ids were read.
    Optional<String> due =
        users.findAccount(id).filter(user -> isDue(user, cutoff)).map(AppUser::getEmail);
    due.ifPresent(email -> dataPurge.purge(id));
    return due;
  }

  /** Removes the sign-in tokens issued to an email. */
  @Transactional(TxType.REQUIRES_NEW)
  void forgetTokens(String email) {
    tokens.deleteByEmail(email);
  }

  private static boolean isDue(AppUser user, OffsetDateTime cutoff) {
    return user.getDeletionRequestedAt() != null && user.getDeletionRequestedAt().isBefore(cutoff);
  }
}
