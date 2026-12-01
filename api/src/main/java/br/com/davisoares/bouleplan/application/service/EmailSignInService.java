package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.in.EmailSignInUseCase;
import br.com.davisoares.bouleplan.application.port.in.RateLimitedException;
import br.com.davisoares.bouleplan.application.port.in.SignInResult;
import br.com.davisoares.bouleplan.application.port.out.EmailLock;
import br.com.davisoares.bouleplan.application.port.out.LoginTokenRepository;
import br.com.davisoares.bouleplan.application.port.out.SignInMailer;
import br.com.davisoares.bouleplan.application.port.out.UserRepository;
import br.com.davisoares.bouleplan.domain.AppUser;
import br.com.davisoares.bouleplan.domain.AuthFailedException;
import br.com.davisoares.bouleplan.domain.LoginToken;
import br.com.davisoares.bouleplan.domain.Secrets;
import br.com.davisoares.bouleplan.domain.UrlText;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;

/** Use cases of the email link and code sign-in. */
@ApplicationScoped
public class EmailSignInService implements EmailSignInUseCase {

  private static final Duration START_WINDOW = Duration.ofMinutes(15);
  private static final Duration ADDRESS_START_WINDOW = Duration.ofHours(1);
  private static final Duration VERIFY_WINDOW = Duration.ofMinutes(15);
  private static final Duration CODE_BUDGET_WINDOW = Duration.ofHours(24);
  private static final int CODE_BUDGET = 10;

  private final LoginTokenRepository tokens;
  private final UserRepository users;
  private final EmailLock emailLock;
  private final SignInMailer mailer;
  private final SignInPolicy policy;
  private final AccountSignIn accounts;
  private final RateLimiter limiter;
  private final AuthSettings settings;
  private final Clock clock;

  /** Wires the outbound ports and collaborators. */
  EmailSignInService(
      LoginTokenRepository tokens,
      UserRepository users,
      EmailLock emailLock,
      SignInMailer mailer,
      SignInPolicy policy,
      AccountSignIn accounts,
      RateLimiter limiter,
      AuthSettings settings,
      Clock clock) {
    this.tokens = tokens;
    this.users = users;
    this.emailLock = emailLock;
    this.mailer = mailer;
    this.policy = policy;
    this.accounts = accounts;
    this.limiter = limiter;
    this.settings = settings;
    this.clock = clock;
  }

  @Override
  @Transactional
  public void start(String email, String clientAddress) {
    String normalized = AppUser.normalizeEmail(email);
    if (!limiter.tryAcquire(
        "start:" + clientAddress, settings.startsPerAddress(), ADDRESS_START_WINDOW)) {
      throw new RateLimitedException();
    }
    emailLock.lock(normalized);
    OffsetDateTime now = OffsetDateTime.now(clock);
    if (tokens.countCreatedSince(normalized, now.minus(START_WINDOW))
        >= settings.startsPerEmail()) {
      throw new RateLimitedException();
    }
    String rawToken = Secrets.newToken();
    String rawCode = Secrets.newCode();
    // A row is kept even when nothing is sent, so the limit cannot reveal which emails exist.
    tokens.save(LoginToken.issue(normalized, rawToken, rawCode, now));
    if (users.findIdByEmail(normalized).isPresent() || policy.allowsSignUp(normalized)) {
      mailer.send(normalized, link(rawToken), rawCode);
    }
  }

  @Override
  @Transactional(dontRollbackOn = AuthFailedException.class)
  public SignInResult verifyToken(String token, String clientAddress) {
    requireVerifyQuota(clientAddress);
    byte[] hash = Secrets.sha256(token);
    // The lock order is the email, then the token, then the user, on every path.
    emailLock.lock(tokens.findEmailByTokenHash(hash).orElseThrow(AuthFailedException::invalid));
    LoginToken stored =
        tokens.findByTokenHashForUpdate(hash).orElseThrow(AuthFailedException::invalid);
    stored.useByLink(OffsetDateTime.now(clock));
    return accounts.withEmail(stored.getEmail());
  }

  @Override
  @Transactional(dontRollbackOn = AuthFailedException.class)
  public SignInResult verifyCode(String email, String code, String clientAddress) {
    requireVerifyQuota(clientAddress);
    String normalized = AppUser.normalizeEmail(email);
    emailLock.lock(normalized);
    OffsetDateTime now = OffsetDateTime.now(clock);
    // Past this many wrong codes the codes of any token are refused; the 256-bit links still work.
    if (tokens.sumAttemptsSince(normalized, now.minus(CODE_BUDGET_WINDOW)) >= CODE_BUDGET) {
      throw AuthFailedException.invalid();
    }
    LoginToken stored =
        tokens.findLatestByEmailForUpdate(normalized).orElseThrow(AuthFailedException::invalid);
    stored.useByCode(code, now);
    return accounts.withEmail(normalized);
  }

  private void requireVerifyQuota(String clientAddress) {
    if (!limiter.tryAcquire(
        "verify:" + clientAddress, settings.verifiesPerAddress(), VERIFY_WINDOW)) {
      throw new RateLimitedException();
    }
  }

  private String link(String rawToken) {
    String base = UrlText.withoutTrailingSlashes(settings.appBaseUrl());
    return base + "/entrar/confirmar?token=" + rawToken;
  }
}
