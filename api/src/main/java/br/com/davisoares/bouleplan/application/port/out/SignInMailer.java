package br.com.davisoares.bouleplan.application.port.out;

/** Delivers the sign-in email. */
public interface SignInMailer {

  /** Sends the link and the code; never blocks on, or fails because of, the mail server. */
  void send(String email, String link, String code);
}
