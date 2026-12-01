package br.com.davisoares.bouleplan.application.port.out;

import br.com.davisoares.bouleplan.domain.UserIdentity;
import java.util.Optional;

/** Persistence port for provider identities. */
public interface UserIdentityRepository {

  /** Persists a new identity. */
  void save(UserIdentity identity);

  /** The Google identity with this subject. */
  Optional<UserIdentity> findGoogle(String subject);
}
