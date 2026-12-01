package br.com.davisoares.bouleplan.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

/** An account: who signs in and owns every other row. */
@Entity
@Table(name = "app_user")
public class AppUser extends PanacheEntityBase {

  public static final int MAX_NAME_LENGTH = 120;
  public static final int MAX_EMAIL_LENGTH = 254;

  /** Days between asking for deletion and the purge of the data. */
  public static final Duration DELETION_GRACE = Duration.ofDays(30);

  @Id @GeneratedValue @UuidGenerator private UUID id;

  @Column(nullable = false, length = MAX_NAME_LENGTH)
  private String name;

  @Column(nullable = false, updatable = false, length = MAX_EMAIL_LENGTH)
  private String email;

  @Column(name = "email_verified_at")
  private OffsetDateTime emailVerifiedAt;

  @Column(name = "terms_accepted_at")
  private OffsetDateTime termsAcceptedAt;

  @Column(name = "terms_version")
  private String termsVersion;

  @Column(name = "deletion_requested_at")
  private OffsetDateTime deletionRequestedAt;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  /** For JPA. */
  protected AppUser() {
    super();
  }

  /**
   * Creates an account whose email is verified. The name is {@code preferredName} when it is a
   * valid name, else the part of the email before the {@code @}.
   */
  public static AppUser signUp(String email, String preferredName, OffsetDateTime now) {
    AppUser user = new AppUser();
    user.email = normalizeEmail(email);
    user.name = initialName(preferredName, user.email);
    user.emailVerifiedAt = now;
    return user;
  }

  /** Trims and lowercases an email, refusing text that cannot be an address. */
  public static String normalizeEmail(String email) {
    String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    int at = normalized.indexOf('@');
    boolean plausible =
        at > 0
            && at == normalized.lastIndexOf('@')
            && at < normalized.length() - 1
            && normalized.length() <= MAX_EMAIL_LENGTH
            && normalized.codePoints().noneMatch(c -> Character.isWhitespace(c) || c < ' ');
    if (!plausible) {
      throw new InvalidAccountException("auth.email.invalid", "Email is not valid");
    }
    return normalized;
  }

  private static String initialName(String preferredName, String email) {
    String name;
    try {
      name = validName(preferredName);
    } catch (InvalidAccountException e) {
      String local = email.substring(0, email.indexOf('@'));
      name = local.substring(0, Math.min(local.length(), MAX_NAME_LENGTH));
    }
    return name;
  }

  private static String validName(String name) {
    return EntityText.validText(
        name, "Account name", "account.name", MAX_NAME_LENGTH, InvalidAccountException::new);
  }

  /** Renames with the rules of an account name: 1 to 120 characters, trimmed. */
  public void rename(String newName) {
    name = validName(newName);
  }

  /** Records that the owner proved control of the email. */
  public void verifyEmail(OffsetDateTime now) {
    if (emailVerifiedAt == null) {
      emailVerifiedAt = now;
    }
  }

  /** Deactivates the account at once; the data is purged after {@link #DELETION_GRACE}. */
  public void requestDeletion(OffsetDateTime now) {
    deletionRequestedAt = now;
  }

  /** Signing in again cancels a pending deletion. */
  @SuppressWarnings("PMD.NullAssignment") // null is how a cleared timestamp is stored
  public void cancelDeletion() {
    deletionRequestedAt = null;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getEmail() {
    return email;
  }

  public OffsetDateTime getEmailVerifiedAt() {
    return emailVerifiedAt;
  }

  public OffsetDateTime getTermsAcceptedAt() {
    return termsAcceptedAt;
  }

  public String getTermsVersion() {
    return termsVersion;
  }

  public OffsetDateTime getDeletionRequestedAt() {
    return deletionRequestedAt;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public OffsetDateTime getUpdatedAt() {
    return updatedAt;
  }
}
