package br.com.davisoares.bouleplan.adapter.out.monitoring;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.davisoares.bouleplan.Anonymous;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jboss.logging.Logger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@QuarkusTest
@Anonymous
@TestProfile(SentryQuarkusLoggingTest.WithDsn.class)
class SentryQuarkusLoggingTest {

  private static final String DSN = "http://key@127.0.0.1:9/1";

  private static final Logger LOG = Logger.getLogger(SentryQuarkusLoggingTest.class);

  /** A DSN that nothing listens on: the capturing callback below drops every event. */
  @SuppressWarnings("PMD.PublicMemberInNonPublicType") // Quarkus builds the profile by reflection
  public static class WithDsn implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("bouleplan.sentry.dsn", DSN);
    }
  }

  @Test
  @DisplayName(
      "a printf-style error logged through the JBoss LogManager arrives formatted and scrubbed")
  void printfMessageArrivesFormattedAndScrubbed() {
    List<SentryEvent> sent = new CopyOnWriteArrayList<>();
    Sentry.init(options -> {
      SentryReporting.configure(options, DSN, "test", "r1");
      SentryOptions.BeforeSendCallback scrubbing = options.getBeforeSend();
      options.setBeforeSend((event, hint) -> {
        sent.add(scrubbing.execute(event, hint));
        return null;
      });
    });

    LOG.errorf("sign-in failed for %s after %d tries", "ana@example.test", 3);

    assertThat(sent).hasSize(1);
    assertThat(sent.get(0).getMessage().getFormatted())
        .isEqualTo("sign-in failed for [email] after 3 tries");
  }
}
