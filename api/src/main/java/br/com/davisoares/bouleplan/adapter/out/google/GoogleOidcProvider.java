package br.com.davisoares.bouleplan.adapter.out.google;

import br.com.davisoares.bouleplan.application.port.in.GoogleSignInException;
import br.com.davisoares.bouleplan.application.port.out.GoogleIdentityProvider;
import br.com.davisoares.bouleplan.application.port.out.GoogleProfile;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.jose4j.jwa.AlgorithmConstraints;
import org.jose4j.jwa.AlgorithmConstraints.ConstraintType;
import org.jose4j.jwk.JsonWebKeySet;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.MalformedClaimException;
import org.jose4j.jwt.consumer.InvalidJwtException;
import org.jose4j.jwt.consumer.JwtConsumer;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;
import org.jose4j.keys.resolvers.JwksVerificationKeyResolver;
import org.jose4j.lang.JoseException;

/** Authorization code flow against Google; the ID token is verified by jose4j. */
@ApplicationScoped
public class GoogleOidcProvider implements GoogleIdentityProvider {

  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final int CLOCK_SKEW_SECONDS = 60;
  private static final int HTTP_OK = 200;

  private final GoogleSettings settings;
  private final ObjectMapper mapper;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

  /** Wires the settings and the JSON reader. */
  public GoogleOidcProvider(GoogleSettings settings, ObjectMapper mapper) {
    this.settings = settings;
    this.mapper = mapper;
  }

  @Override
  public boolean enabled() {
    return settings.clientId().filter(id -> !id.isBlank()).isPresent()
        && settings.clientSecret().filter(secret -> !secret.isBlank()).isPresent();
  }

  @Override
  public String authorizationUrl(String state, String nonce, String codeChallenge) {
    Map<String, String> query = new ConcurrentHashMap<>();
    query.put("response_type", "code");
    query.put("client_id", settings.clientId().orElseThrow());
    query.put("redirect_uri", settings.redirectUri());
    query.put("scope", "openid email profile");
    query.put("state", state);
    query.put("nonce", nonce);
    query.put("code_challenge", codeChallenge);
    query.put("code_challenge_method", "S256");
    query.put("prompt", "select_account");
    return settings.authorizationEndpoint() + "?" + form(query);
  }

  @Override
  public GoogleProfile redeem(String code, String codeVerifier, String nonce) {
    try {
      JwtClaims claims = consumer().processToClaims(idToken(code, codeVerifier));
      if (!nonce.equals(claims.getStringClaimValue("nonce"))) {
        throw new GoogleSignInException("The ID token nonce does not match");
      }
      return new GoogleProfile(
          claims.getSubject(),
          claims.getStringClaimValue("email"),
          Boolean.TRUE.equals(claims.getClaimValue("email_verified", Boolean.class)),
          claims.getStringClaimValue("name"));
    } catch (InvalidJwtException | MalformedClaimException e) {
      throw new GoogleSignInException("The ID token is not valid", e);
    }
  }

  private String idToken(String code, String codeVerifier) {
    Map<String, String> body = new ConcurrentHashMap<>();
    body.put("grant_type", "authorization_code");
    body.put("code", code);
    body.put("code_verifier", codeVerifier);
    body.put("client_id", settings.clientId().orElseThrow());
    body.put("client_secret", settings.clientSecret().orElseThrow());
    body.put("redirect_uri", settings.redirectUri());
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(settings.tokenEndpoint()))
            .timeout(TIMEOUT)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form(body)))
            .build();
    String token = get(request).path("id_token").asText("");
    if (token.isEmpty()) {
      throw new GoogleSignInException("The token response has no ID token");
    }
    return token;
  }

  private JwtConsumer consumer() {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(settings.jwksUri())).timeout(TIMEOUT).GET().build();
    try {
      JsonWebKeySet keys = new JsonWebKeySet(send(request));
      String issuer = settings.issuer();
      return new JwtConsumerBuilder()
          .setVerificationKeyResolver(new JwksVerificationKeyResolver(keys.getJsonWebKeys()))
          .setJwsAlgorithmConstraints(
              new AlgorithmConstraints(
                  ConstraintType.PERMIT, AlgorithmIdentifiers.RSA_USING_SHA256))
          .setExpectedIssuers(true, issuer, issuer.replaceFirst("^https?://", ""))
          .setExpectedAudience(settings.clientId().orElseThrow())
          .setRequireExpirationTime()
          .setRequireSubject()
          .setAllowedClockSkewInSeconds(CLOCK_SKEW_SECONDS)
          .build();
    } catch (JoseException e) {
      throw new GoogleSignInException("The signing keys could not be read", e);
    }
  }

  private JsonNode get(HttpRequest request) {
    try {
      return mapper.readTree(send(request));
    } catch (IOException e) {
      throw new GoogleSignInException("Google answered with something unreadable", e);
    }
  }

  @SuppressWarnings("PMD.DoNotUseThreads") // restores the interrupt flag
  private String send(HttpRequest request) {
    try {
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != HTTP_OK) {
        throw new GoogleSignInException("Google answered " + response.statusCode());
      }
      return response.body();
    } catch (IOException e) {
      throw new GoogleSignInException("Google could not be reached", e);
    } catch (InterruptedException e) {
      // Restores the flag so the caller still sees the interrupt.
      Thread.currentThread().interrupt();
      throw new GoogleSignInException("Interrupted while waiting for Google", e);
    }
  }

  private static String form(Map<String, String> values) {
    return values.entrySet().stream()
        .map(entry ->
            URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8)
                + "="
                + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
        .collect(Collectors.joining("&"));
  }
}
