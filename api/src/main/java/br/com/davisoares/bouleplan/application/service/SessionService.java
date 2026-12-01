package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.in.AuthenticateSessionUseCase;
import br.com.davisoares.bouleplan.application.port.in.AuthenticatedSession;
import br.com.davisoares.bouleplan.application.port.in.SignOutUseCase;
import br.com.davisoares.bouleplan.application.port.out.CurrentUser;
import br.com.davisoares.bouleplan.application.port.out.SessionRepository;
import br.com.davisoares.bouleplan.domain.Secrets;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;

/** Use cases of the session cookie. */
@ApplicationScoped
public class SessionService implements AuthenticateSessionUseCase, SignOutUseCase {

  private final SessionRepository sessions;
  private final CurrentUser currentUser;
  private final Clock clock;

  /** Wires the outbound ports. */
  SessionService(SessionRepository sessions, CurrentUser currentUser, Clock clock) {
    this.sessions = sessions;
    this.currentUser = currentUser;
    this.clock = clock;
  }

  @Override
  @Transactional
  public Optional<AuthenticatedSession> authenticate(String sessionToken) {
    OffsetDateTime now = OffsetDateTime.now(clock);
    return sessions
        .findByTokenHash(Secrets.sha256(sessionToken))
        .filter(session -> session.isValidAt(now))
        .map(session -> new AuthenticatedSession(session.getUserId(), session.renew(now)));
  }

  @Override
  @Transactional
  public void signOut(String sessionToken) {
    sessions.deleteByTokenHash(Secrets.sha256(sessionToken));
  }

  @Override
  @Transactional
  public void signOutEverywhere() {
    sessions.deleteByUser(currentUser.id());
  }
}
