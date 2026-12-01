package br.com.davisoares.bouleplan.adapter.out.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.davisoares.bouleplan.application.port.in.GoogleSignInException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GoogleOidcProviderTest {

  private static final String LOOPBACK = "http://localhost:";

  /** Settings whose endpoints all point at one base address. */
  private record Settings(Optional<String> clientId, Optional<String> clientSecret, String base)
      implements GoogleSettings {

    @Override
    public Optional<String> redirectUri() {
      return Optional.of("http://app.test/callback");
    }

    @Override
    public Optional<String> issuer() {
      return Optional.of(base);
    }

    @Override
    public Optional<String> authorizationEndpoint() {
      return Optional.of(base + "/authorize");
    }

    @Override
    public Optional<String> tokenEndpoint() {
      return Optional.of(base + "/token");
    }

    @Override
    public Optional<String> jwksUri() {
      return Optional.of(base + "/jwks");
    }
  }

  /** Settings with nothing set but a client, as an unset variable leaves them. */
  private record Bare() implements GoogleSettings {

    @Override
    public Optional<String> clientId() {
      return Optional.of("id");
    }

    @Override
    public Optional<String> clientSecret() {
      return Optional.of("secret");
    }

    @Override
    public Optional<String> redirectUri() {
      return Optional.of(" ");
    }

    @Override
    public Optional<String> issuer() {
      return Optional.empty();
    }

    @Override
    public Optional<String> authorizationEndpoint() {
      return Optional.empty();
    }

    @Override
    public Optional<String> tokenEndpoint() {
      return Optional.empty();
    }

    @Override
    public Optional<String> jwksUri() {
      return Optional.empty();
    }
  }

  private static GoogleOidcProvider provider(GoogleSettings settings, ObjectMapper mapper) {
    return new GoogleOidcProvider(settings, mapper, "http://app.test/", Clock.systemUTC());
  }

  private static GoogleOidcProvider provider(String base) {
    return provider(
        new Settings(Optional.of("id"), Optional.of("secret"), base), new ObjectMapper());
  }

  private static HttpServer server(int status, String body) throws IOException {
    HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(status, bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
    server.start();
    return server;
  }

  @Test
  @DisplayName("Google is enabled only with a client id and a secret")
  void enabled() {
    assertThat(provider("x").enabled()).isTrue();
    assertThat(provider(new Settings(Optional.empty(), Optional.of("s"), "x"), null).enabled())
        .isFalse();
    assertThat(provider(new Settings(Optional.of("i"), Optional.empty(), "x"), null).enabled())
        .isFalse();
    assertThat(provider(new Settings(Optional.of(" "), Optional.of("s"), "x"), null).enabled())
        .isFalse();
    assertThat(provider(new Settings(Optional.of("i"), Optional.of(" "), "x"), null).enabled())
        .isFalse();
  }

  @Test
  @DisplayName("the authorization URL carries the code flow and PKCE parameters, encoded")
  void authorizationUrl() {
    String url = provider("http://g.test").authorizationUrl("st ate", "n", "c");

    assertThat(url)
        .startsWith("http://g.test/authorize?")
        .contains("response_type=code", "client_id=id", "state=st+ate", "code_challenge=c")
        .contains("redirect_uri=http%3A%2F%2Fapp.test%2Fcallback");
  }

  @Test
  @DisplayName("an unreachable token endpoint is a sign-in failure")
  void unreachable() {
    assertThatThrownBy(() -> provider(LOOPBACK + "1").redeem("c", "v", "n"))
        .isInstanceOf(GoogleSignInException.class);
  }

  @Test
  @DisplayName("a token endpoint that refuses, or answers without an ID token, is a failure")
  void badTokenResponses() throws IOException {
    for (int status : new int[] {400, 500}) {
      HttpServer refusing = server(status, "{}");
      try {
        assertThatThrownBy(
                () -> provider(LOOPBACK + refusing.getAddress().getPort()).redeem("c", "v", "n"))
            .isInstanceOf(GoogleSignInException.class)
            .hasMessageContaining(String.valueOf(status));
      } finally {
        refusing.stop(0);
      }
    }
    for (String body : new String[] {"{}", "not json", "{\"id_token\": \"\"}"}) {
      HttpServer odd = server(200, body);
      try {
        assertThatThrownBy(
                () -> provider(LOOPBACK + odd.getAddress().getPort()).redeem("c", "v", "n"))
            .isInstanceOf(GoogleSignInException.class);
      } finally {
        odd.stop(0);
      }
    }
  }

  @Test
  @DisplayName("an ID token that is not a JWT, or keys that are not JWKS, are failures")
  void badTokenOrKeys() throws IOException {
    HttpServer notJwt = server(200, "{\"id_token\": \"abc\", \"keys\": []}");
    try {
      assertThatThrownBy(
              () -> provider(LOOPBACK + notJwt.getAddress().getPort()).redeem("c", "v", "n"))
          .isInstanceOf(GoogleSignInException.class);
    } finally {
      notJwt.stop(0);
    }
  }

  @Test
  @DisplayName("without settings, Google's own endpoints and the app's callback are used")
  void defaults() {
    String url = provider(new Bare(), new ObjectMapper()).authorizationUrl("s", "n", "c");

    assertThat(url)
        .startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
        .contains("redirect_uri=http%3A%2F%2Fapp.test%2Fapi%2Fauth%2Fgoogle%2Fcallback");
  }
}
