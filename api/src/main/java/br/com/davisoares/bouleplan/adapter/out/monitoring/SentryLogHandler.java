package br.com.davisoares.bouleplan.adapter.out.monitoring;

import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.SentryLevel;
import io.sentry.protocol.Message;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.SimpleFormatter;

/** Sends log records of level ERROR and above to Sentry. */
final class SentryLogHandler extends Handler {

  private static final String SDK_LOGGER_PREFIX = "io.sentry";

  private final Formatter formatter = new SimpleFormatter();

  SentryLogHandler() {
    super();
    setLevel(Level.SEVERE);
  }

  @Override
  public void publish(LogRecord record) {
    String logger = record.getLoggerName();
    if (record.getLevel().intValue() < Level.SEVERE.intValue()
        || (logger != null && logger.startsWith(SDK_LOGGER_PREFIX))) {
      return;
    }
    SentryEvent event = new SentryEvent(record.getThrown());
    event.setLevel(SentryLevel.ERROR);
    event.setLogger(logger);
    Message message = new Message();
    message.setFormatted(formatter.formatMessage(record));
    event.setMessage(message);
    Sentry.captureEvent(event);
  }

  @Override
  public void flush() {
    // Sentry flushes on its own and on close.
  }

  @Override
  public void close() {
    // Sentry is closed by SentryReporting.
  }
}
