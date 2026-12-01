package br.com.davisoares.bouleplan.adapter.out.google;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import java.util.Optional;

/** Google OpenID Connect configuration; the endpoints are overridable to point at a stub. */
@ConfigMapping(prefix = "bouleplan.google")
public interface GoogleSettings {

  /** OAuth client id; Google sign-in is off without it. */
  Optional<String> clientId();

  /** OAuth client secret. */
  Optional<String> clientSecret();

  /** Where Google sends the browser back to; must be registered with the client. */
  String redirectUri();

  /** Expected {@code iss} of the ID token. */
  @WithDefault("https://accounts.google.com")
  String issuer();

  /** Where the browser is sent to authorize. */
  @WithDefault("https://accounts.google.com/o/oauth2/v2/auth")
  String authorizationEndpoint();

  /** Where the server exchanges the code. */
  @WithDefault("https://oauth2.googleapis.com/token")
  String tokenEndpoint();

  /** Where the signing keys are published. */
  @WithDefault("https://www.googleapis.com/oauth2/v3/certs")
  String jwksUri();
}
