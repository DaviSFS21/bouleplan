package br.com.davisoares.bouleplan;

import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import io.quarkus.mailer.reactive.ReactiveMailer;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stands in for the blocking mailer, so a test can make the mail server fail or stall. When it
 * works, the mail goes through the reactive mailer, which still ends in the mock mailbox.
 */
@Alternative
@Priority(1)
@ApplicationScoped
public class MailerFaults implements Mailer {

  /** What the mail server does next. */
  public enum Mode {
    WORKS,
    FAILS,
    STALLS
  }

  private static final AtomicReference<Mode> MODE = new AtomicReference<>(Mode.WORKS);
  private static final long STALL_MILLIS = 3_000;

  private final ReactiveMailer delegate;

  /** Wires the reactive mailer. */
  public MailerFaults(ReactiveMailer delegate) {
    this.delegate = delegate;
  }

  /** Sets the behaviour of the mail server. */
  public static void set(Mode mode) {
    MODE.set(mode);
  }

  @Override
  @SuppressWarnings("PMD.DoNotUseThreads") // the stall is a sleep on the sending thread
  public void send(Mail... mails) {
    Mode mode = MODE.get();
    if (mode == Mode.FAILS) {
      throw new IllegalStateException("The mail server is down");
    }
    if (mode == Mode.STALLS) {
      try {
        Thread.sleep(STALL_MILLIS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    delegate.send(mails).await().indefinitely();
  }
}
