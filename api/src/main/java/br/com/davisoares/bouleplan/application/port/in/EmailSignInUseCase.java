package br.com.davisoares.bouleplan.application.port.in;

/** Sign-in with a one-time link or code sent by email. */
public interface EmailSignInUseCase {

  /**
   * Sends a link and a code when the address may sign in. The caller cannot tell whether one was
   * sent.
   */
  void start(String email, String clientAddress);

  /** Signs in with the token of the link. */
  SignInResult verifyToken(String token, String clientAddress);

  /** Signs in with the code sent to the email. */
  SignInResult verifyCode(String email, String code, String clientAddress);
}
