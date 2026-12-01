package br.com.davisoares.bouleplan.adapter.out.mail;

import br.com.davisoares.bouleplan.application.port.out.SignInMailer;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.reactive.ReactiveMailer;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

/** Sends the sign-in email through the configured SMTP server, without waiting for it. */
@ApplicationScoped
public class SmtpSignInMailer implements SignInMailer {

  private static final Logger LOG = Logger.getLogger(SmtpSignInMailer.class);

  private final ReactiveMailer mailer;

  /** Wires the mailer. */
  public SmtpSignInMailer(ReactiveMailer mailer) {
    this.mailer = mailer;
  }

  @Override
  public void send(String email, String link, String code) {
    Mail mail =
        Mail.withText(email, SignInEmail.SUBJECT, SignInEmail.text(link, code))
            .setHtml(SignInEmail.html(link, code));
    // Not waiting keeps the response time the same whether or not an email is sent.
    mailer
        .send(mail)
        .subscribe()
        .with(done -> {}, failure -> LOG.error("Sign-in email failed", failure));
  }
}
