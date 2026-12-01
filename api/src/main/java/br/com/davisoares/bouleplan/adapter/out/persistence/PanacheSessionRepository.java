package br.com.davisoares.bouleplan.adapter.out.persistence;

import br.com.davisoares.bouleplan.application.port.out.SessionRepository;
import br.com.davisoares.bouleplan.domain.UserSession;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Panache implementation of {@link SessionRepository}. */
@ApplicationScoped
public class PanacheSessionRepository
    implements SessionRepository, PanacheRepositoryBase<UserSession, UUID> {

  @Override
  public void save(UserSession session) {
    persist(session);
  }

  @Override
  public Optional<UserSession> findByTokenHash(byte[] tokenHash) {
    return find("tokenHash = ?1", tokenHash).firstResultOptional();
  }

  @Override
  public void deleteByTokenHash(byte[] tokenHash) {
    delete("tokenHash = ?1", tokenHash);
  }

  @Override
  public void deleteByUser(UUID userId) {
    delete("userId", userId);
  }

  @Override
  public long deleteExpired(OffsetDateTime now) {
    return delete("expiresAt <= ?1", now);
  }
}
