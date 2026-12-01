package br.com.davisoares.bouleplan.adapter.out.google;

import br.com.davisoares.bouleplan.application.port.in.GoogleSignInException;
import br.com.davisoares.bouleplan.application.port.out.GoogleIdentityProvider;
import br.com.davisoares.bouleplan.application.port.out.GoogleProfile;
import br.com.davisoares.bouleplan.domain.UrlText;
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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jose4j.jwa.AlgorithmConstraints;
import org.jose4j.jwa.AlgorithmConstraints.ConstraintType;
import org.jose4j.jwk.JsonWebKeySet;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.MalformedClaimException;
import org.jose4j.jwt.consumer.ErrorCodes;
import org.jose4j.jwt.consumer.InvalidJwtException;
import org.jose4j.jwt.consumer.JwtConsumer;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;
import org.jose4j.keys.resolvers.JwksVerificationKeyResolver;
import org.jose4j.lang.JoseException;

/** Authorization code flow against Google; the ID token is verified by jose4j. */
@SuppressWarnings({
  "PMD.ExcessiveImports",
  "PMD.TooManyMethods"
}) // one small step of the OIDC flow per method
@ApplicationScoped
public class GoogleOidcProvider implements GoogleIdentityProvider {

  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final int CLOCK_SKEW_SECONDS = 60;
  private static final int HTTP_OK = 200;

  private static final Duration KEYS_TTL = Duration.ofHours(1);

  private final GoogleSettings settings;
  private final ObjectMapper mapper;
  private final String appBaseUrl;
  private final Clock clock;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
  private final AtomicReference<CachedKeys> cachedKeys = new AtomicReference<>();

  private record CachedKeys(JsonWebKeySet set, Instant fetchedAt) {}

  /** Wires the settings, the JSON reader, the app address and the clock. */
  public GoogleOidcProvider(
      GoogleSettings settings,
      ObjectMapper mapper,
      @ConfigProperty(name = "bouleplan.auth.app-base-url") String appBaseUrl,
      Clock clock) {
    this.settings = settings;
    this.mapper = mapper;
    this.appBaseUrl = UrlText.withoutTrailingSlashes(appBaseUrl);
    this.clock = clock;
  }

  private static String valueOr(Optional<String> value, String fallback) {
    return value.filter(text -> !text.isBlank()).orElse(fallback);
  }

  private String redirectUri() {
    return valueOr(settings.redirectUri(), appBaseUrl + "/api/auth/google/callback");
  }

  private String issuer() {
    return valueOr(settings.issuer(), "https://accounts.google.com");
  }

  private String tokenEndpoint() {
    return valueOr(settings.tokenEndpoint(), "https://oauth2.googleapis.com/token");
  }

  private String jwksUri() {
    return valueOr(settings.jwksUri(), "https://www.googleapis.com/oauth2/v3/certs");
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
    query.put("redirect_uri", redirectUri());
    query.put("scope", "openid email profile");
    query.put("state", state);
    query.put("nonce", nonce);
    query.put("code_challenge", codeChallenge);
    query.put("code_challenge_method", "S256");
    query.put("prompt", "select_account");
    String endpoint =
        valueOr(settings.authorizationEndpoint(), "https://accounts.google.com/o/oauth2/v2/auth");
    return endpoint + "?" + form(query);
  }

  @Override
  public GoogleProfile redeem(String code, String codeVerifier, String nonce) {
    String idToken = idToken(code, codeVerifier);
    JwtClaims claims;
    try {
      claims = consumer(false).processToClaims(idToken);
    } catch (InvalidJwtException first) {
      claims = reprocessWithFreshKeys(first, idToken);
    }
    return profile(claims, nonce);
  }

  /** An unknown key id usually means Google rotated its keys: read them again, once. */
  private JwtClaims reprocessWithFreshKeys(InvalidJwtException first, String idToken) {
    boolean keyProblem =
        first.hasErrorCode(ErrorCodes.SIGNATURE_INVALID)
            || first.hasErrorCode(ErrorCodes.MISCELLANEOUS);
    if (!keyProblem) {
      throw new GoogleSignInException("The ID token is not valid", first);
    }
    try {
      return consumer(true).processToClaims(idToken);
    } catch (InvalidJwtException second) {
      throw new GoogleSignInException("The ID token is not valid", second);
    }
  }

  private static GoogleProfile profile(JwtClaims claims, String nonce) {
    try {
      if (!nonce.equals(claims.getStringClaimValue("nonce"))) {
        throw new GoogleSignInException("The ID token nonce does not match");
      }
      return new GoogleProfile(
          claims.getSubject(),
          claims.getStringClaimValue("email"),
          Boolean.TRUE.equals(claims.getClaimValue("email_verified", Boolean.class)),
          claims.getStringClaimValue("name"));
    } catch (MalformedClaimException e) {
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
    body.put("redirect_uri", redirectUri());
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(tokenEndpoint()))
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

  private JwtConsumer consumer(boolean refresh) {
    String issuer = issuer();
    return new JwtConsumerBuilder()
        .setVerificationKeyResolver(new JwksVerificationKeyResolver(keys(refresh).getJsonWebKeys()))
        .setJwsAlgorithmConstraints(
            new AlgorithmConstraints(ConstraintType.PERMIT, AlgorithmIdentifiers.RSA_USING_SHA256))
        .setExpectedIssuers(true, issuer, UrlText.withoutScheme(issuer))
        .setExpectedAudience(settings.clientId().orElseThrow())
        .setRequireExpirationTime()
        .setRequireSubject()
        .setAllowedClockSkewInSeconds(CLOCK_SKEW_SECONDS)
        .build();
  }

  /** Google's keys, kept for {@link #KEYS_TTL} and read again on demand. */
  private JsonWebKeySet keys(boolean refresh) {
    Instant now = clock.instant();
    CachedKeys cached = cachedKeys.get();
    boolean stale = cached == null || refresh || cached.fetchedAt().plus(KEYS_TTL).isBefore(now);
    if (stale) {
      HttpRequest request =
          HttpRequest.newBuilder(URI.create(jwksUri())).timeout(TIMEOUT).GET().build();
      try {
        cached = new CachedKeys(new JsonWebKeySet(send(request)), now);
        cachedKeys.set(cached);
      } catch (JoseException e) {
        throw new GoogleSignInException("The signing keys could not be read", e);
      }
    }
    return cached.set();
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
