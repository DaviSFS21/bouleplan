package br.com.davisoares.bouleplan.application.port.out;

import br.com.davisoares.bouleplan.domain.AppUser;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for accounts. */
public interface UserRepository {

  /** Persists a new account. */
  void save(AppUser user);

  /** An account by id. */
  Optional<AppUser> findAccount(UUID id);

  /** An account by normalized email. */
  Optional<AppUser> findByEmail(String email);

  /** Ids of the accounts whose deletion was requested before the cutoff. */
  List<UUID> findIdsDeletionRequestedBefore(OffsetDateTime cutoff);
}
