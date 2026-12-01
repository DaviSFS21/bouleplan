package br.com.davisoares.bouleplan.adapter.in.rest;

import static io.restassured.RestAssured.given;

import br.com.davisoares.bouleplan.TestUsers;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Test helpers shared by the sign-in tests. */
public final class AuthApi {

  private static final String EMAIL_END = "\"}";
  public static final String START_PATH = "/auth/email/start";
  public static final String VERIFY_PATH = "/auth/email/verify";
  public static final String SESSION_COOKIE = TestUsers.SESSION_COOKIE;
  public static final String RATE_LIMITED = "auth.rate-limited";
  public static final String CODE_INVALID = "auth.code.invalid";
  public static final String CODE_EXPIRED = "auth.code.expired";
  public static final String UNAUTHORIZED = "auth.required";

  private static final AtomicInteger ADDRESSES = new AtomicInteger();
  private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");
  private static final Pattern CODE = Pattern.compile("entrada: (\\d{6})");

  /** The link token and the code of one sign-in email. */
  public record Sent(String token, String code) {}

  private AuthApi() {}

  /** A client address no other test uses, so the in-memory limits never collide. */
  public static String freshAddress() {
    int n = ADDRESSES.incrementAndGet();
    return "10." + (n / 65_536 % 256) + "." + (n / 256 % 256) + "." + (n % 256);
  }

  /** An address no other test uses. */
  public static String freshEmail() {
    return "person-" + UUID.randomUUID() + "@example.test";
  }

  /** Asks for a sign-in email from a client address. */
  public static Response start(String email, String address) {
    return given()
        .header("Origin", TestUsers.ORIGIN)
        .header("X-Forwarded-For", address)
        .contentType(ContentType.JSON)
        .body("{\"email\": \"" + email + EMAIL_END)
        .post(START_PATH);
  }

  /** A start whose client address arrives as several {@code X-Forwarded-For} lines. */
  public static Response startViaLines(String email, String... forwardedLines) {
    io.restassured.specification.RequestSpecification request =
        given()
            .header("Origin", TestUsers.ORIGIN)
            .contentType(ContentType.JSON)
            .body("{\"email\": \"" + email + EMAIL_END);
    for (String line : forwardedLines) {
      request = request.header("X-Forwarded-For", line);
    }
    return request.post(START_PATH);
  }

  /** Verifies a link token. */
  public static Response verifyToken(String token, String address) {
    return post(VERIFY_PATH, "{\"token\": \"" + token + EMAIL_END, address);
  }

  /** Verifies an email and code. */
  public static Response verifyCode(String email, String code, String address) {
    return post(
        VERIFY_PATH, "{\"email\": \"" + email + "\", \"code\": \"" + code + EMAIL_END, address);
  }

  /** Posts a JSON body from a client address. */
  public static Response post(String path, String body, String address) {
    return given()
        .header("Origin", TestUsers.ORIGIN)
        .header("X-Forwarded-For", address)
        .contentType(ContentType.JSON)
        .body(body)
        .post(path);
  }

  /** Waits for the nth email to an address (the mailer is asynchronous) and reads its secrets. */
  public static Sent awaitMail(MockMailbox mailbox, String email, int count) {
    long deadline = System.nanoTime() + 5_000_000_000L;
    List<Mail> mails = mailbox.getMailsSentTo(email);
    while (mails.size() < count && System.nanoTime() < deadline) {
      Thread.onSpinWait();
      mails = mailbox.getMailsSentTo(email);
    }
    if (mails.size() < count) {
      throw new AssertionError("No email number " + count + " for " + email);
    }
    String text = mails.get(count - 1).getText();
    Matcher token = TOKEN.matcher(text);
    Matcher code = CODE.matcher(text);
    if (!token.find() || !code.find()) {
      throw new AssertionError("The email has no link or code: " + text);
    }
    return new Sent(token.group(1), code.group(1));
  }

  /** Signs the email in by link and returns the answer. */
  public static Response signedInAs(String email, MockMailbox mailbox) {
    String address = freshAddress();
    start(email, address).then().statusCode(202);
    return verifyToken(awaitMail(mailbox, email, 1).token(), address);
  }
}
