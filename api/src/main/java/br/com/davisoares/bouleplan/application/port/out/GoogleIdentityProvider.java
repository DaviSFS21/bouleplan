package br.com.davisoares.bouleplan.application.port.out;

/** Talks to Google: builds the authorization URL and redeems the code for a verified profile. */
public interface GoogleIdentityProvider {

  /** Whether a client id and secret are configured. */
  boolean enabled();

  /** The URL that starts the authorization code flow with PKCE. */
  String authorizationUrl(String state, String nonce, String codeChallenge);

  /**
   * Exchanges the code and verifies the ID token: signature, issuer, audience, expiry and nonce.
   *
   * @throws br.com.davisoares.bouleplan.application.port.in.GoogleSignInException when any check
   *     fails
   */
  GoogleProfile redeem(String code, String codeVerifier, String nonce);
}
