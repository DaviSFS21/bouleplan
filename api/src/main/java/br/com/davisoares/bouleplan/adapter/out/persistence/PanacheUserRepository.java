package br.com.davisoares.bouleplan.adapter.out.persistence;

import br.com.davisoares.bouleplan.application.port.out.UserRepository;
import br.com.davisoares.bouleplan.domain.AppUser;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Panache implementation of {@link UserRepository}. */
@ApplicationScoped
public class PanacheUserRepository implements UserRepository, PanacheRepositoryBase<AppUser, UUID> {

  @Override
  public void save(AppUser user) {
    persist(user);
  }

  @Override
  public Optional<AppUser> findAccount(UUID id) {
    return findByIdOptional(id);
  }

  @Override
  public Optional<UUID> findIdByEmail(String email) {
    return getEntityManager()
        .createQuery("select u.id from AppUser u where u.email = ?1", UUID.class)
        .setParameter(1, email)
        .getResultStream()
        .findFirst();
  }

  @Override
  public List<UUID> findIdsDeletionRequestedBefore(OffsetDateTime cutoff) {
    return getEntityManager()
        .createQuery("select u.id from AppUser u where u.deletionRequestedAt < ?1", UUID.class)
        .setParameter(1, cutoff)
        .getResultList();
  }
}
