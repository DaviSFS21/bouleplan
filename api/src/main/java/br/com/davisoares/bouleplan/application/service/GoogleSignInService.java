package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.in.GoogleAuthorization;
import br.com.davisoares.bouleplan.application.port.in.GoogleSignInException;
import br.com.davisoares.bouleplan.application.port.in.GoogleSignInUseCase;
import br.com.davisoares.bouleplan.application.port.in.SignInResult;
import br.com.davisoares.bouleplan.application.port.out.GoogleIdentityProvider;
import br.com.davisoares.bouleplan.application.port.out.GoogleProfile;
import br.com.davisoares.bouleplan.domain.Secrets;
import jakarta.enterprise.context.ApplicationScoped;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/** Use cases of the Google sign-in. */
@ApplicationScoped
public class GoogleSignInService implements GoogleSignInUseCase {

  private static final String SEPARATOR = ".";
  private static final int COOKIE_PARTS = 3;

  private final GoogleIdentityProvider provider;
  private final AccountSignIn accounts;

  /** Wires the Google port and the account lookup. */
  GoogleSignInService(GoogleIdentityProvider provider, AccountSignIn accounts) {
    this.provider = provider;
    this.accounts = accounts;
  }

  @Override
  public boolean enabled() {
    return provider.enabled();
  }

  @Override
  public GoogleAuthorization begin() {
    String state = Secrets.newToken();
    String nonce = Secrets.newToken();
    String verifier = Secrets.newToken();
    String challenge =
        Base64.getUrlEncoder().withoutPadding().encodeToString(Secrets.sha256(verifier));
    return new GoogleAuthorization(
        provider.authorizationUrl(state, nonce, challenge),
        String.join(SEPARATOR, state, nonce, verifier));
  }

  @Override
  public SignInResult complete(String code, String state, String stateCookie) {
    String[] parts = stateCookie == null ? new String[0] : stateCookie.split("\\.", -1);
    if (code == null
        || state == null
        || parts.length != COOKIE_PARTS
        || !MessageDigest.isEqual(
            parts[0].getBytes(StandardCharsets.UTF_8), state.getBytes(StandardCharsets.UTF_8))) {
      throw new GoogleSignInException("The state does not match the browser that started the flow");
    }
    GoogleProfile profile = provider.redeem(code, parts[2], parts[1]);
    if (!profile.emailVerified()) {
      throw new GoogleSignInException("The Google email is not verified");
    }
    return accounts.withGoogle(profile);
  }
}
