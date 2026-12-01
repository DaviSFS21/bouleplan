package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.in.AuthenticationRequiredException;
import br.com.davisoares.bouleplan.application.port.in.DeleteAccountUseCase;
import br.com.davisoares.bouleplan.application.port.in.GetAccountUseCase;
import br.com.davisoares.bouleplan.application.port.in.UpdateAccountUseCase;
import br.com.davisoares.bouleplan.application.port.out.CurrentUser;
import br.com.davisoares.bouleplan.application.port.out.SessionRepository;
import br.com.davisoares.bouleplan.application.port.out.UserLock;
import br.com.davisoares.bouleplan.application.port.out.UserRepository;
import br.com.davisoares.bouleplan.domain.AppUser;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.OffsetDateTime;

/** Use cases of the signed-in account. */
@ApplicationScoped
public class AccountService
    implements GetAccountUseCase, UpdateAccountUseCase, DeleteAccountUseCase {

  private final UserRepository users;
  private final SessionRepository sessions;
  private final CurrentUser currentUser;
  private final UserLock userLock;
  private final Clock clock;

  /** Wires the outbound ports. */
  AccountService(
      UserRepository users,
      SessionRepository sessions,
      CurrentUser currentUser,
      UserLock userLock,
      Clock clock) {
    this.users = users;
    this.sessions = sessions;
    this.currentUser = currentUser;
    this.userLock = userLock;
    this.clock = clock;
  }

  @Override
  public AppUser current() {
    return users.findAccount(currentUser.id()).orElseThrow(AuthenticationRequiredException::new);
  }

  @Override
  @Transactional
  public AppUser rename(String name) {
    // Locked before loading, so a concurrent deletion request is not written over.
    userLock.lock(currentUser.id());
    AppUser user = current();
    user.rename(name);
    return user;
  }

  @Override
  @Transactional
  public void requestDeletion() {
    userLock.lock(currentUser.id());
    current().requestDeletion(OffsetDateTime.now(clock));
    sessions.deleteByUser(currentUser.id());
  }
}
