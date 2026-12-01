package br.com.davisoares.bouleplan.application.port.in;

/** Sign-in with Google through the authorization code flow with PKCE. */
public interface GoogleSignInUseCase {

  /** Whether Google sign-in is configured. */
  boolean enabled();

  /** Starts the flow. */
  GoogleAuthorization begin();

  /**
   * Finishes the flow.
   *
   * @throws SignUpNotAllowedException when the email is not allowed to create an account
   * @throws GoogleSignInException when the state, code or ID token is not valid
   */
  SignInResult complete(String code, String state, String stateCookie);
}
