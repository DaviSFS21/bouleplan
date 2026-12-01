package br.com.davisoares.bouleplan.application.port.out;

import br.com.davisoares.bouleplan.domain.UserSession;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for sessions. */
public interface SessionRepository {

  /** Persists a new session. */
  void save(UserSession session);

  /** The session whose token has this hash. */
  Optional<UserSession> findByTokenHash(byte[] tokenHash);

  /** Removes the session whose token has this hash. */
  void deleteByTokenHash(byte[] tokenHash);

  /** Removes every session of the user. */
  void deleteByUser(UUID userId);

  /** Removes the sessions that expired before {@code now}; returns how many. */
  long deleteExpired(OffsetDateTime now);
}
