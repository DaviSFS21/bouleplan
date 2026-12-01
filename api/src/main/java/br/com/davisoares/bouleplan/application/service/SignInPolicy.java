package br.com.davisoares.bouleplan.application.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Locale;

/** The invite-only rule for new accounts. */
@ApplicationScoped
class SignInPolicy {

  private final AuthSettings settings;

  SignInPolicy(AuthSettings settings) {
    this.settings = settings;
  }

  /** Whether a new account may be created for the email. */
  boolean allowsSignUp(String normalizedEmail) {
    return settings.signup() == SignUpMode.OPEN || invited().contains(normalizedEmail);
  }

  private List<String> invited() {
    return settings.invitedEmails().orElse(List.of()).stream()
        .map(email -> email.strip().toLowerCase(Locale.ROOT))
        .filter(email -> !email.isEmpty())
        .toList();
  }
}
