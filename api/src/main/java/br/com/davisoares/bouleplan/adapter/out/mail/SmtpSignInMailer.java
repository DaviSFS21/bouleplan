package br.com.davisoares.bouleplan.adapter.out.mail;

import br.com.davisoares.bouleplan.application.port.out.SignInMailer;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import java.util.Optional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/**
 * Sends the sign-in email through the configured SMTP server. It waits for the commit of the
 * transaction that stored the token, and then sends from a worker thread with no transaction, so a
 * slow or failing mail server never changes the answer of the request.
 */
@ApplicationScoped
public class SmtpSignInMailer implements SignInMailer {

  private static final Logger LOG = Logger.getLogger(SmtpSignInMailer.class);

  private final Event<PendingMail> events;
  private final Mailer mailer;
  private final String subjectPrefix;

  /** An email waiting for the commit of the transaction that fired it. */
  record PendingMail(Mail mail) {}

  /** Wires the event source, the mailer and the subject prefix. */
  public SmtpSignInMailer(
      Event<PendingMail> events,
      Mailer mailer,
      @ConfigProperty(name = "bouleplan.mail.subject-prefix") Optional<String> subjectPrefix) {
    this.events = events;
    this.mailer = mailer;
    this.subjectPrefix = subjectPrefix.orElse("");
  }

  @Override
  public void send(String email, String link, String code) {
    Mail mail =
        Mail.withText(email, subjectPrefix + SignInEmail.SUBJECT, SignInEmail.text(link, code))
            .setHtml(SignInEmail.html(link, code));
    events.fire(new PendingMail(mail));
  }

  void afterCommit(@Observes(during = TransactionPhase.AFTER_SUCCESS) PendingMail pending) {
    Infrastructure.getDefaultWorkerPool().execute(() -> deliver(pending.mail()));
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException") // any mail failure is only logged
  private void deliver(Mail mail) {
    try {
      mailer.send(mail);
    } catch (RuntimeException e) {
      LOG.error("Sign-in email failed", e);
    }
  }
}
