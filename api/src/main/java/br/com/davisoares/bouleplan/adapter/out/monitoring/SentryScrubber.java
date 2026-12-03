package br.com.davisoares.bouleplan.adapter.out.monitoring;

import io.sentry.SentryEvent;
import io.sentry.protocol.Message;
import io.sentry.protocol.SentryException;
import java.util.List;
import java.util.regex.Pattern;

/** Removes personal data from an event before it leaves the process. */
final class SentryScrubber {

  // The lookbehind lets a match start only at a token boundary, which keeps the scan linear.
  private static final Pattern EMAIL =
      Pattern.compile("(?<![\\w.+-])[\\w.+-]++@[\\w-]++(?:\\.[\\w-]++)++");

  private SentryScrubber() {}

  static String scrub(String text) {
    return text == null ? null : EMAIL.matcher(text).replaceAll("[email]");
  }

  /** The {@code beforeSend} callback: scrubs text, and keeps request and user data out. */
  static SentryEvent beforeSend(SentryEvent event) {
    Message message = event.getMessage();
    if (message != null) {
      message.setMessage(scrub(message.getMessage()));
      message.setFormatted(scrub(message.getFormatted()));
    }
    List<SentryException> exceptions = event.getExceptions();
    if (exceptions != null) {
      exceptions.forEach(exception -> exception.setValue(scrub(exception.getValue())));
    }
    event.setRequest(null);
    event.setUser(null);
    return event;
  }
}
