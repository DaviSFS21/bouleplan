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
  public void invalidateOpen(String email, OffsetDateTime now) {
    update("usedAt = ?2 where email = ?1 and usedAt is null", email, now);
  }

  @Override
  public long deleteCreatedBefore(OffsetDateTime cutoff) {
    return delete("createdAt < ?1", cutoff);
  }
}
