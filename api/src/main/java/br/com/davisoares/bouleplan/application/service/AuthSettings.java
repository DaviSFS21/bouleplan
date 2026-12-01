package br.com.davisoares.bouleplan.application.service;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import java.util.List;
import java.util.Optional;

/** Sign-in configuration. */
@ConfigMapping(prefix = "bouleplan.auth")
public interface AuthSettings {

  /** Public address of the web app, used in email links and to check the {@code Origin}. */
  String appBaseUrl();

  /** Who may create an account. */
  @WithDefault("invite")
  SignUpMode signup();

  /** Emails that may create an account in invite-only mode. */
  Optional<List<String>> invitedEmails();

  /** Sign-in emails per address in 15 minutes. */
  @WithDefault("5")
  int startsPerEmail();

  /** Sign-in emails per client address in an hour. */
  @WithDefault("20")
  int startsPerAddress();

  /** Verification attempts per client address in 15 minutes. */
  @WithDefault("10")
  int verifiesPerAddress();
}
