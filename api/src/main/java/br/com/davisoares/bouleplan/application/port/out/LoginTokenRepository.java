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

  /** The email a token was issued to, read without locking it. */
  Optional<String> findEmailByTokenHash(byte[] tokenHash);

  /** The newest token of the email, locked until the transaction ends. */
  Optional<LoginToken> findLatestByEmailForUpdate(String email);

  /** How many tokens were issued to the email since {@code since}. */
  long countCreatedSince(String email, OffsetDateTime since);

  /** Wrong codes guessed, over all tokens issued to the email since {@code since}. */
  long sumAttemptsSince(String email, OffsetDateTime since);

  /** Removes every token issued to the email. */
  void deleteByEmail(String email);

  /** Removes the tokens issued before the cutoff; returns how many. */
  long deleteCreatedBefore(OffsetDateTime cutoff);
}
