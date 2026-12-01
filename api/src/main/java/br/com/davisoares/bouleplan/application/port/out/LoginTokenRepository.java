package br.com.davisoares.bouleplan.application.port.out;

import br.com.davisoares.bouleplan.domain.LoginToken;
import java.time.OffsetDateTime;
import java.util.Optional;

/** Persistence port for one-time sign-in tokens. */
public interface LoginTokenRepository {

  /** Persists a new token. */
  void save(LoginToken token);

  /** The token with this hash, locked until the transaction ends. */
  Optional<LoginToken> findByTokenHashForUpdate(byte[] tokenHash);

  /** The newest token of the email, locked until the transaction ends. */
  Optional<LoginToken> findLatestByEmailForUpdate(String email);

  /** How many tokens were issued to the email since {@code since}. */
  long countCreatedSince(String email, OffsetDateTime since);

  /** Voids the unused tokens of the email. */
  void invalidateOpen(String email, OffsetDateTime now);

  /** Removes the tokens issued before the cutoff; returns how many. */
  long deleteCreatedBefore(OffsetDateTime cutoff);
}
