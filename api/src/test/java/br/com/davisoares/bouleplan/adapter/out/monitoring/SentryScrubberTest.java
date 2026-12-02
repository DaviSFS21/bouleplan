package br.com.davisoares.bouleplan.adapter.out.monitoring;

import static org.assertj.core.api.Assertions.assertThat;

import io.sentry.SentryEvent;
import io.sentry.protocol.Message;
import io.sentry.protocol.Request;
import io.sentry.protocol.SentryException;
import io.sentry.protocol.User;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class SentryScrubberTest {

  @Test
  @DisplayName("email addresses are replaced in any text")
  void scrubsEmails() {
    assertThat(SentryScrubber.scrub("no mail for Ana.Silva+x@Example.com.br, retry"))
        .isEqualTo("no mail for [email], retry");
  }

  @Test
  @DisplayName("text without an address, and null, pass through")
  void leavesOtherText() {
    assertThat(SentryScrubber.scrub("plain @ text")).isEqualTo("plain @ text");
    assertThat(SentryScrubber.scrub(null)).isNull();
  }

  @Test
  @Timeout(value = 5, unit = TimeUnit.SECONDS)
  @DisplayName("a very long input without an email is scrubbed in linear time")
  void longInputCompletes() {
    String longText = "a.".repeat(100_000) + " ana@example.test";

    assertThat(SentryScrubber.scrub(longText)).endsWith(" [email]");
  }

  @Test
  @DisplayName("beforeSend scrubs the message and exceptions and drops request and user data")
  void beforeSendScrubsEvent() {
    SentryEvent event = new SentryEvent();
    Message message = new Message();
    message.setMessage("failed for a@b.test");
    message.setFormatted("failed for a@b.test");
    event.setMessage(message);
    SentryException exception = new SentryException();
    exception.setValue("bad address c@d.test");
    event.setExceptions(List.of(exception));
    event.setRequest(new Request());
    event.setUser(new User());

    SentryEvent result = SentryScrubber.beforeSend(event);

    assertThat(result.getMessage().getMessage()).isEqualTo("failed for [email]");
    assertThat(result.getMessage().getFormatted()).isEqualTo("failed for [email]");
    assertThat(result.getExceptions().get(0).getValue()).isEqualTo("bad address [email]");
    assertThat(result.getRequest()).isNull();
    assertThat(result.getUser()).isNull();
  }

  @Test
  @DisplayName("beforeSend accepts an event with no message and no exceptions")
  void beforeSendToleratesEmptyEvent() {
    assertThat(SentryScrubber.beforeSend(new SentryEvent())).isNotNull();
  }
}
