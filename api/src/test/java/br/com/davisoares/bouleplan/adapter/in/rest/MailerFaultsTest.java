package br.com.davisoares.bouleplan.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.davisoares.bouleplan.Anonymous;
import br.com.davisoares.bouleplan.MailerFaults;
import br.com.davisoares.bouleplan.MailerFaults.Mode;
import br.com.davisoares.bouleplan.TestUsers;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@QuarkusTest
@Anonymous
class MailerFaultsTest {

  @Inject MockMailbox mailbox;

  @AfterEach
  void mailServerWorksAgain() {
    MailerFaults.set(Mode.WORKS);
  }

  @Test
  @DisplayName("a failing mail server changes nothing: same 202, same body, token row kept")
  void failingMailerIsInvisible() {
    String known = TestUsers.create("Known", AuthApi.freshEmail()).email();
    String unknown = AuthApi.freshEmail();
    MailerFaults.set(Mode.FAILS);

    io.restassured.response.Response knownAnswer = AuthApi.start(known, AuthApi.freshAddress());
    io.restassured.response.Response unknownAnswer = AuthApi.start(unknown, AuthApi.freshAddress());

    assertThat(knownAnswer.statusCode()).isEqualTo(202).isEqualTo(unknownAnswer.statusCode());
    assertThat(knownAnswer.asString()).isEqualTo(unknownAnswer.asString());
    assertThat(TestTokens.tokenRows(known)).isEqualTo(1);
    assertThat(TestTokens.tokenRows(unknown)).isEqualTo(1);
    assertThat(mailbox.getMailsSentTo(known)).isEmpty();
  }

  @Test
  @DisplayName("a slow mail server does not slow the answer, and the email still arrives")
  void slowMailerDoesNotSlowTheAnswer() {
    String known = TestUsers.create("Known", AuthApi.freshEmail()).email();
    MailerFaults.set(Mode.STALLS);

    long started = System.nanoTime();
    AuthApi.start(known, AuthApi.freshAddress()).then().statusCode(202);
    long elapsedMillis = (System.nanoTime() - started) / 1_000_000;

    assertThat(elapsedMillis).isLessThan(2_000);
    AuthApi.awaitMail(mailbox, known, 1);
  }

  @Test
  @DisplayName("the email carries a token that was committed")
  void tokenInTheEmailWorks() {
    String known = TestUsers.create("Known", AuthApi.freshEmail()).email();
    String address = AuthApi.freshAddress();

    AuthApi.start(known, address).then().statusCode(202);

    AuthApi.verifyToken(AuthApi.awaitMail(mailbox, known, 1).token(), address)
        .then()
        .statusCode(200);
  }
}
