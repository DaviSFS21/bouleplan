package br.com.davisoares.bouleplan.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

/** A one-time sign-in link and code sent to an email address; only hashes are stored. */
@Entity
@Table(name = "login_token")
public class LoginToken extends PanacheEntityBase {

  /** How long a link or code works. */
  public static final Duration LIFETIME = Duration.ofMinutes(15);

  /** Wrong code guesses a token tolerates. */
  public static final int MAX_ATTEMPTS = 5;

  @Id @GeneratedValue @UuidGenerator private UUID id;

  @Column(nullable = false, updatable = false, length = AppUser.MAX_EMAIL_LENGTH)
  private String email;

  @Column(name = "token_hash", nullable = false, updatable = false)
  private byte[] tokenHash;

  @Column(name = "code_hash", nullable = false, updatable = false)
  private byte[] codeHash;

  @Column(name = "expires_at", nullable = false, updatable = false)
  private OffsetDateTime expiresAt;

  @Column(name = "used_at")
  private OffsetDateTime usedAt;

  @Column(nullable = false)
  private int attempts;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  /** For JPA. */
  protected LoginToken() {
    super();
  }

  /** Issues a token for a normalized email, valid for {@link #LIFETIME} from {@code now}. */
  public static LoginToken issue(
      String email, String rawToken, String rawCode, OffsetDateTime now) {
    LoginToken token = new LoginToken();
    token.email = email;
    token.tokenHash = Secrets.sha256(rawToken);
    token.codeHash = hashOf(email, rawCode);
    token.expiresAt = now.plus(LIFETIME);
    return token;
  }

  /** The stored form of a code: bound to the email, so equal codes do not look alike. */
  public static byte[] hashOf(String email, String rawCode) {
    return Secrets.sha256(email + ":" + rawCode);
  }

  /** Checks the link token. */
  public void useByLink(OffsetDateTime now) {
    requireOpen(now);
    usedAt = now;
  }

  /** Checks the code; a wrong one counts as an attempt. */
  public void useByCode(String rawCode, OffsetDateTime now) {
    requireOpen(now);
    if (!Secrets.sameHash(codeHash, hashOf(email, rawCode))) {
      attempts++;
      throw AuthFailedException.invalid();
    }
    usedAt = now;
  }

  private void requireOpen(OffsetDateTime now) {
    if (usedAt != null || attempts >= MAX_ATTEMPTS) {
      throw AuthFailedException.invalid();
    }
    if (!expiresAt.isAfter(now)) {
      throw AuthFailedException.expired();
    }
  }

  /** Voids an unused token, as a newer one replaces it. */
  public void invalidate(OffsetDateTime now) {
    if (usedAt == null) {
      usedAt = now;
    }
  }

  public UUID getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public OffsetDateTime getExpiresAt() {
    return expiresAt;
  }

  public OffsetDateTime getUsedAt() {
    return usedAt;
  }

  public int getAttempts() {
    return attempts;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }
}
