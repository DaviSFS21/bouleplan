package br.com.davisoares.bouleplan.adapter.out.persistence;

import br.com.davisoares.bouleplan.application.port.out.UserIdentityRepository;
import br.com.davisoares.bouleplan.domain.UserIdentity;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;
import java.util.UUID;

/** Panache implementation of {@link UserIdentityRepository}. */
@ApplicationScoped
public class PanacheUserIdentityRepository
    implements UserIdentityRepository, PanacheRepositoryBase<UserIdentity, UUID> {

  @Override
  public void save(UserIdentity identity) {
    persist(identity);
  }

  @Override
  public Optional<UserIdentity> findGoogle(String subject) {
    return find("provider = ?1 and subject = ?2", UserIdentity.GOOGLE, subject)
        .firstResultOptional();
  }
}
