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

/** A server-side session; only the hash of its cookie token is stored. */
@Entity
@Table(name = "user_session")
public class UserSession extends PanacheEntityBase {

  /** How long a session lives after its last renewal. */
  public static final Duration LIFETIME = Duration.ofDays(30);

  /** A session is renewed at most this often, to avoid a write on every request. */
  public static final Duration RENEWAL_INTERVAL = Duration.ofHours(1);

  @Id @GeneratedValue @UuidGenerator private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "token_hash", nullable = false, updatable = false)
  private byte[] tokenHash;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @Column(name = "last_seen_at", nullable = false)
  private OffsetDateTime lastSeenAt;

  @Column(name = "expires_at", nullable = false)
  private OffsetDateTime expiresAt;

  /** For JPA. */
  protected UserSession() {
    super();
  }

  /** Opens a session for the user that lasts {@link #LIFETIME} from {@code now}. */
  public static UserSession open(UUID userId, byte[] tokenHash, OffsetDateTime now) {
    UserSession session = new UserSession();
    session.userId = userId;
    session.tokenHash = tokenHash.clone();
    session.lastSeenAt = now;
    session.expiresAt = now.plus(LIFETIME);
    return session;
  }

  /** Whether the session has not run out at {@code now}. */
  public boolean isValidAt(OffsetDateTime now) {
    return expiresAt.isAfter(now);
  }

  /** Slides the expiry forward when the last renewal is at least {@link #RENEWAL_INTERVAL} old. */
  public boolean renew(OffsetDateTime now) {
    boolean due = !lastSeenAt.plus(RENEWAL_INTERVAL).isAfter(now);
    if (due) {
      lastSeenAt = now;
      expiresAt = now.plus(LIFETIME);
    }
    return due;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public OffsetDateTime getLastSeenAt() {
    return lastSeenAt;
  }

  public OffsetDateTime getExpiresAt() {
    return expiresAt;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }
}
