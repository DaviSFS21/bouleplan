package br.com.davisoares.bouleplan.adapter.in.rest;

import br.com.davisoares.bouleplan.domain.UserSession;
import jakarta.ws.rs.core.NewCookie;

/** The cookies of the sign-in: host-only, secure, and out of reach of scripts. */
final class SessionCookies {

  static final String SESSION = "__Host-bp_session";
  static final String OAUTH = "__Host-bp_oauth";

  private static final int OAUTH_SECONDS = 600;

  private SessionCookies() {}

  static NewCookie sessionCookie(String token) {
    return cookie(SESSION, token, (int) UserSession.LIFETIME.toSeconds());
  }

  static NewCookie clearSessionCookie() {
    return cookie(SESSION, "", 0);
  }

  static NewCookie oauthCookie(String value) {
    return cookie(OAUTH, value, OAUTH_SECONDS);
  }

  static NewCookie clearOauthCookie() {
    return cookie(OAUTH, "", 0);
  }

  private static NewCookie cookie(String name, String value, int maxAge) {
    // No Domain attribute and Path=/ are what the __Host- prefix requires.
    return new NewCookie.Builder(name)
        .value(value)
        .path("/")
        .maxAge(maxAge)
        .secure(true)
        .httpOnly(true)
        .sameSite(NewCookie.SameSite.LAX)
        .build();
  }
}
