package br.com.davisoares.bouleplan.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.davisoares.bouleplan.Anonymous;
import br.com.davisoares.bouleplan.TestUsers;
import br.com.davisoares.bouleplan.adapter.in.rest.AuthApi;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@QuarkusTest
@Anonymous
@TestProfile(MailSubjectPrefixTest.Staging.class)
class MailSubjectPrefixTest {

  @Inject MockMailbox mailbox;

  /** The prefix staging sets, with its trailing space. */
  @SuppressWarnings("PMD.PublicMemberInNonPublicType") // Quarkus builds the profile by reflection
  public static class Staging implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("bouleplan.mail.subject-prefix", "[homolog] ");
    }
  }

  @Test
  @DisplayName("the configured prefix is prepended verbatim to the sign-in subject")
  void prefixIsPrepended() {
    String email = TestUsers.create("Known", AuthApi.freshEmail()).email();
    AuthApi.start(email, AuthApi.freshAddress()).then().statusCode(202);

    AuthApi.awaitMail(mailbox, email, 1);

    assertThat(mailbox.getMailsSentTo(email).get(0).getSubject())
        .isEqualTo("[homolog] Seu acesso ao Bouléplan");
  }
}
