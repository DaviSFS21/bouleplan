package br.com.davisoares.bouleplan.adapter.out.google;

import io.smallrye.config.ConfigMapping;
import java.util.Optional;

/**
 * Google OpenID Connect configuration. Every value may be absent or empty, as an unset variable
 * passed through by Docker Compose is; the provider then uses Google's own address.
 */
@ConfigMapping(prefix = "bouleplan.google")
public interface GoogleSettings {

  /** OAuth client id; Google sign-in is off without it. */
  Optional<String> clientId();

  /** OAuth client secret. */
  Optional<String> clientSecret();

  /**
   * Where Google sends the browser back to; defaults to the app's {@code
   * /api/auth/google/callback}.
   */
  Optional<String> redirectUri();

  /** Expected {@code iss} of the ID token. */
  Optional<String> issuer();

  /** Where the browser is sent to authorize. */
  Optional<String> authorizationEndpoint();

  /** Where the server exchanges the code. */
  Optional<String> tokenEndpoint();

  /** Where the signing keys are published. */
  Optional<String> jwksUri();
}
