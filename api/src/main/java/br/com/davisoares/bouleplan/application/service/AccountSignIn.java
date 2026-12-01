package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.in.SignInResult;
import br.com.davisoares.bouleplan.application.port.in.SignUpNotAllowedException;
import br.com.davisoares.bouleplan.application.port.out.EmailLock;
import br.com.davisoares.bouleplan.application.port.out.GoogleProfile;
import br.com.davisoares.bouleplan.application.port.out.UserIdentityRepository;
import br.com.davisoares.bouleplan.application.port.out.UserLock;
import br.com.davisoares.bouleplan.application.port.out.UserRepository;
import br.com.davisoares.bouleplan.domain.AppUser;
import br.com.davisoares.bouleplan.domain.AuthFailedException;
import br.com.davisoares.bouleplan.domain.UserIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Finds or creates the account of a verified identity and opens its session. */
@ApplicationScoped
class AccountSignIn {

  private final UserRepository users;
  private final UserIdentityRepository identities;
  private final UserLock userLock;
  private final EmailLock emailLock;
  private final SignInPolicy policy;
  private final SessionIssuer sessions;
  private final Clock clock;

  AccountSignIn(
      UserRepository users,
      UserIdentityRepository identities,
      UserLock userLock,
      EmailLock emailLock,
      SignInPolicy policy,
      SessionIssuer sessions,
      Clock clock) {
    this.users = users;
    this.identities = identities;
    this.userLock = userLock;
    this.emailLock = emailLock;
    this.policy = policy;
    this.sessions = sessions;
    this.clock = clock;
  }

  /** Signs in the owner of a verified email, creating the account when the policy allows. */
  @Transactional(dontRollbackOn = AuthFailedException.class)
  SignInResult withEmail(String email) {
    emailLock.lock(email);
    Optional<AppUser> existing = lockedByEmail(email);
    if (existing.isEmpty() && !policy.allowsSignUp(email)) {
      throw AuthFailedException.invalid();
    }
    return existing.map(this::enter).orElseGet(() -> signUp(email, null));
  }

  /** Signs in a verified Google profile: by subject, else by verified email, else by invite. */
  @Transactional(dontRollbackOn = SignUpNotAllowedException.class)
  SignInResult withGoogle(GoogleProfile profile) {
    String email = AppUser.normalizeEmail(profile.email());
    emailLock.lock(email);
    Optional<AppUser> linked =
        identities.findGoogle(profile.subject()).flatMap(i -> locked(i.getUserId()));
    return linked.map(this::enter).orElseGet(() -> linkByEmail(email, profile));
  }

  private SignInResult linkByEmail(String email, GoogleProfile profile) {
    Optional<AppUser> sameEmail = lockedByEmail(email);
    if (sameEmail.isEmpty() && !policy.allowsSignUp(email)) {
      throw new SignUpNotAllowedException();
    }
    SignInResult result = sameEmail.map(this::enter).orElseGet(() -> signUp(email, profile.name()));
    identities.save(UserIdentity.ofGoogle(result.user().getId(), profile.subject()));
    return result;
  }

  /** Takes the user's lock before loading, so a purge or a sign-in cannot act on stale state. */
  private Optional<AppUser> lockedByEmail(String email) {
    return users.findIdByEmail(email).flatMap(this::locked);
  }

  private Optional<AppUser> locked(UUID id) {
    userLock.lock(id);
    return users.findAccount(id);
  }

  private SignInResult enter(AppUser user) {
    user.verifyEmail(OffsetDateTime.now(clock));
    user.cancelDeletion();
    return new SignInResult(user, sessions.open(user.getId()), false);
  }

  private SignInResult signUp(String email, String name) {
    AppUser user = AppUser.signUp(email, name, OffsetDateTime.now(clock));
    users.save(user);
    return new SignInResult(user, sessions.open(user.getId()), true);
  }
}
