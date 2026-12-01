package br.com.davisoares.bouleplan.adapter.in.rest;

import br.com.davisoares.bouleplan.application.port.in.AuthenticateSessionUseCase;
import br.com.davisoares.bouleplan.application.port.in.AuthenticatedSession;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.security.identity.IdentityProviderManager;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.request.AuthenticationRequest;
import io.quarkus.security.runtime.QuarkusPrincipal;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.vertx.core.http.Cookie;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Authenticates requests by the session cookie; the principal name is the user id. */
@ApplicationScoped
public class SessionAuthenticationMechanism implements HttpAuthenticationMechanism {

  /** Routing-context key under which a renewed session's token waits for the response. */
  static final String RENEWED = "bouleplan.session.renewed";

  private final AuthenticateSessionUseCase sessions;
  private final ObjectMapper mapper;

  /** Wires the inbound port and the JSON writer. */
  public SessionAuthenticationMechanism(AuthenticateSessionUseCase sessions, ObjectMapper mapper) {
    this.sessions = sessions;
    this.mapper = mapper;
  }

  @Override
  public Uni<SecurityIdentity> authenticate(
      RoutingContext context, IdentityProviderManager identityProviderManager) {
    Cookie cookie = context.request().getCookie(SessionCookies.SESSION);
    Uni<SecurityIdentity> identity = Uni.createFrom().nullItem();
    if (cookie != null && !cookie.getValue().isEmpty()) {
      identity =
          Uni.createFrom()
              .item(() -> sessions.authenticate(cookie.getValue()))
              .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
              .map(
                  found -> found.map(session -> identityOf(session, cookie, context)).orElse(null));
    }
    return identity;
  }

  private static SecurityIdentity identityOf(
      AuthenticatedSession session, Cookie cookie, RoutingContext context) {
    if (session.renewed()) {
      context.put(RENEWED, cookie.getValue());
    }
    return QuarkusSecurityIdentity.builder()
        .setPrincipal(new QuarkusPrincipal(session.userId().toString()))
        .build();
  }

  @Override
  public Uni<ChallengeData> getChallenge(RoutingContext context) {
    return Uni.createFrom().item(new ChallengeData(401, null, null));
  }

  @Override
  public Uni<Boolean> sendChallenge(RoutingContext context) {
    Problem problem =
        new Problem(
            "/problems/auth",
            "Authentication required",
            401,
            "A valid session is required",
            "auth.required");
    try {
      context
          .response()
          .setStatusCode(401)
          .putHeader("Content-Type", Problem.MEDIA_TYPE)
          .end(mapper.writeValueAsString(problem), StandardCharsets.UTF_8.name());
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("A problem always serializes", e);
    }
    return Uni.createFrom().item(true);
  }

  @Override
  public Set<Class<? extends AuthenticationRequest>> getCredentialTypes() {
    return Set.of();
  }
}
