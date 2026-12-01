package br.com.davisoares.bouleplan.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

/** Links an account to a provider's stable subject; never matched by email. */
@Entity
@Table(name = "user_identity")
public class UserIdentity extends PanacheEntityBase {

  /** The only provider so far. */
  public static final String GOOGLE = "google";

  @Id @GeneratedValue @UuidGenerator private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(nullable = false, updatable = false)
  private String provider;

  @Column(nullable = false, updatable = false)
  private String subject;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  /** For JPA. */
  protected UserIdentity() {
    super();
  }

  /** Links the user to a Google subject. */
  public static UserIdentity ofGoogle(UUID userId, String subject) {
    UserIdentity identity = new UserIdentity();
    identity.userId = userId;
    identity.provider = GOOGLE;
    identity.subject = subject;
    return identity;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getProvider() {
    return provider;
  }

  public String getSubject() {
    return subject;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }
}
