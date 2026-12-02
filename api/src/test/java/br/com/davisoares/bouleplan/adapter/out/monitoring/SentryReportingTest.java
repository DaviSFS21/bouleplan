package br.com.davisoares.bouleplan.adapter.out.monitoring;

import static org.assertj.core.api.Assertions.assertThat;

import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.SentryLevel;
import io.sentry.SentryOptions;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SentryReportingTest {

  private static final String DSN = "https://key@sentry.test/1";

  private final List<SentryEvent> sent = new ArrayList<>();

  @AfterEach
  void closeSentry() {
    Sentry.close();
  }

  @Test
  @DisplayName(
      "the options carry the environment and release and keep personal data and tracing off")
  void options() {
    SentryOptions options = new SentryOptions();

    SentryReporting.configure(options, DSN, "staging", "abc123");

    assertThat(options.getDsn()).isEqualTo(DSN);
    assertThat(options.getEnvironment()).isEqualTo("staging");
    assertThat(options.getRelease()).isEqualTo("abc123");
    assertThat(options.isSendDefaultPii()).isFalse();
    assertThat(options.getTracesSampleRate()).isNull();
    assertThat(options.getMaxBreadcrumbs()).isZero();
    assertThat(options.getBeforeSend()).isNotNull();
  }

  @Test
  @DisplayName("a blank environment and release are left unset")
  void blankValues() {
    SentryOptions options = new SentryOptions();

    SentryReporting.configure(options, DSN, "", " ");

    assertThat(options.getRelease()).isNull();
    assertThat(options.getEnvironment()).isEqualTo("production");
  }

  @Test
  @DisplayName("an error record with an exception becomes a scrubbed event")
  void errorRecordIsReported() {
    initCapturing();
    LogRecord logRecord = new LogRecord(Level.SEVERE, "send to {0} failed");
    logRecord.setParameters(new Object[] {"a@b.test"});
    logRecord.setLoggerName("br.com.davisoares.bouleplan.Something");
    logRecord.setThrown(new IllegalStateException("boom for c@d.test"));

    new SentryLogHandler().publish(logRecord);

    assertThat(sent).hasSize(1);
    SentryEvent event = sent.get(0);
    assertThat(event.getLevel()).isEqualTo(SentryLevel.ERROR);
    assertThat(event.getMessage().getFormatted()).isEqualTo("send to [email] failed");
    assertThat(event.getExceptions().get(0).getValue()).isEqualTo("boom for [email]");
  }

  @Test
  @DisplayName("records below error and records of the Sentry SDK are ignored")
  void otherRecordsAreIgnored() {
    initCapturing();
    SentryLogHandler handler = new SentryLogHandler();

    handler.publish(new LogRecord(Level.WARNING, "just a warning"));
    LogRecord own = new LogRecord(Level.SEVERE, "sdk failure");
    own.setLoggerName("io.sentry.transport");
    handler.publish(own);

    assertThat(sent).isEmpty();
  }

  private void initCapturing() {
    Sentry.init(options -> {
      SentryReporting.configure(options, DSN, "test", "r1");
      SentryOptions.BeforeSendCallback scrubbing = options.getBeforeSend();
      options.setBeforeSend((event, hint) -> {
        sent.add(scrubbing.execute(event, hint));
        return null;
      });
    });
  }
}
