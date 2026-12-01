package br.com.davisoares.bouleplan.adapter.out.persistence;

import br.com.davisoares.bouleplan.application.port.out.LoginTokenRepository;
import br.com.davisoares.bouleplan.domain.LoginToken;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Panache implementation of {@link LoginTokenRepository}. */
@ApplicationScoped
public class PanacheLoginTokenRepository
    implements LoginTokenRepository, PanacheRepositoryBase<LoginToken, UUID> {

  @Override
  public void save(LoginToken token) {
    persist(token);
  }

  @Override
  public Optional<LoginToken> findByTokenHashForUpdate(byte[] tokenHash) {
    return find("tokenHash = ?1", tokenHash)
        .withLock(LockModeType.PESSIMISTIC_WRITE)
        .firstResultOptional();
  }

  @Override
  public Optional<String> findEmailByTokenHash(byte[] tokenHash) {
    return getEntityManager()
        .createQuery("select t.email from LoginToken t where t.tokenHash = ?1", String.class)
        .setParameter(1, tokenHash)
        .getResultStream()
        .findFirst();
  }

  @Override
  public Optional<LoginToken> findLatestByEmailForUpdate(String email) {
    return find("email = ?1 order by createdAt desc, id", email)
        .withLock(LockModeType.PESSIMISTIC_WRITE)
        .firstResultOptional();
  }

  @Override
  public long countCreatedSince(String email, OffsetDateTime since) {
    return count("email = ?1 and createdAt > ?2", email, since);
  }

  @Override
  public long sumAttemptsSince(String email, OffsetDateTime since) {
    return getEntityManager()
        .createQuery(
            "select coalesce(sum(t.attempts), 0) from LoginToken t"
                + " where t.email = ?1 and t.createdAt > ?2",
            Long.class)
        .setParameter(1, email)
        .setParameter(2, since)
        .getSingleResult();
  }

  @Override
  public void deleteByEmail(String email) {
    delete("email = ?1", email);
  }

  @Override
  public long deleteCreatedBefore(OffsetDateTime cutoff) {
    return delete("createdAt < ?1", cutoff);
  }
}
