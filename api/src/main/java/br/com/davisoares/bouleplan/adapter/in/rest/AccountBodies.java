package br.com.davisoares.bouleplan.adapter.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Set;

/** Strict readers of the account and sign-in bodies. */
final class AccountBodies {

  private static final String EMAIL_KEY = "email";
  private static final Set<String> EMAIL_BODY = Set.of(EMAIL_KEY);
  private static final Set<String> VERIFY_BODY = Set.of("token", EMAIL_KEY, "code");
  private static final Set<String> NAME_BODY = Set.of("name");

  /** The two shapes of a verification body. */
  record Verification(String token, String email, String code) {

    boolean byLink() {
      return token != null;
    }
  }

  private AccountBodies() {}

  static String email(ObjectMapper mapper, String body) {
    return JsonFields.mandatory(
        JsonBodies.text(JsonBodies.readObject(mapper, body, EMAIL_BODY), EMAIL_KEY));
  }

  static String name(ObjectMapper mapper, String body) {
    return JsonFields.mandatory(
        JsonBodies.text(JsonBodies.readObject(mapper, body, NAME_BODY), "name"));
  }

  static Verification verification(ObjectMapper mapper, String body) {
    JsonNode root = JsonBodies.readObject(mapper, body, VERIFY_BODY);
    String token = JsonBodies.text(root, "token").value();
    String email = JsonBodies.text(root, EMAIL_KEY).value();
    String code = JsonBodies.text(root, "code").value();
    boolean byLink = token != null && email == null && code == null;
    boolean byCode = token == null && email != null && code != null;
    if (!byLink && !byCode) {
      throw new MalformedRequestException();
    }
    return new Verification(token, email, code);
  }
}
