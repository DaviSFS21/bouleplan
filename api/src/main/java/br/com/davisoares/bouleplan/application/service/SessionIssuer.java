package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.out.SessionRepository;
import br.com.davisoares.bouleplan.domain.Secrets;
import br.com.davisoares.bouleplan.domain.UserSession;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Opens sessions and hands out their raw tokens. */
@ApplicationScoped
class SessionIssuer {

  private final SessionRepository sessions;
  private final Clock clock;

  SessionIssuer(SessionRepository sessions, Clock clock) {
    this.sessions = sessions;
    this.clock = clock;
  }

  /** Opens a session for the user; the raw token is returned once and never stored. */
  String open(UUID userId) {
    String token = Secrets.newToken();
    sessions.save(UserSession.open(userId, Secrets.sha256(token), OffsetDateTime.now(clock)));
    return token;
  }
}
