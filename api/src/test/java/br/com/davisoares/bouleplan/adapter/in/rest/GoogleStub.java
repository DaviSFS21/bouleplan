package br.com.davisoares.bouleplan.adapter.in.rest;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.jose4j.jwk.JsonWebKeySet;
import org.jose4j.jwk.RsaJsonWebKey;
import org.jose4j.jwk.RsaJwkGenerator;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.NumericDate;
import org.jose4j.lang.JoseException;

/** A fake Google: publishes a signing key and trades codes for ID tokens. */
final class GoogleStub implements AutoCloseable {

  static final int PORT = 19_877;
  static final String ISSUER = "http://localhost:" + PORT;
  static final String CLIENT_ID = "test-client-id";

  private final AtomicReference<RsaJsonWebKey> key = new AtomicReference<>();
  private final AtomicInteger reads = new AtomicInteger();
  private final AtomicInteger rotations = new AtomicInteger();
  private final HttpServer server;
  private final Map<String, String> tokens = new ConcurrentHashMap<>();
  private final AtomicReference<Map<String, String>> lastForm = new AtomicReference<>(Map.of());

  GoogleStub() throws IOException, JoseException {
    rotateKey();
    server = HttpServer.create(new InetSocketAddress("localhost", PORT), 0);
    server.createContext("/jwks", this::jwks);
    server.createContext("/token", this::token);
    server.start();
  }

  /** Publishes a new signing key, as Google does from time to time. */
  void rotateKey() throws JoseException {
    RsaJsonWebKey fresh = RsaJwkGenerator.generateJwk(2048);
    fresh.setKeyId("stub-key-" + rotations.incrementAndGet());
    key.set(fresh);
  }

  /** How many times the published keys were fetched. */
  int keyReads() {
    return reads.get();
  }

  /** The ID token Google would issue for the subject, answered for the code. */
  void issue(String code, String subject, String email, String nonce) throws JoseException {
    issue(code, subject, email, nonce, claims -> {});
  }

  /** Like {@link #issue(String, String, String, String)}, with the chance to bend the claims. */
  void issue(String code, String subject, String email, String nonce, Consumer<JwtClaims> tweak)
      throws JoseException {
    JwtClaims claims = new JwtClaims();
    claims.setIssuer(ISSUER);
    claims.setAudience(CLIENT_ID);
    claims.setSubject(subject);
    claims.setExpirationTimeMinutesInTheFuture(10);
    claims.setIssuedAtToNow();
    claims.setClaim("nonce", nonce);
    claims.setClaim("email", email);
    claims.setClaim("email_verified", true);
    claims.setClaim("name", "Pessoa Google");
    tweak.accept(claims);
    tokens.put(code, sign(claims, key.get()));
  }

  /** Signs claims with another key than the published one. */
  void issueForged(String code, String subject, String email, String nonce) throws JoseException {
    JwtClaims claims = new JwtClaims();
    claims.setIssuer(ISSUER);
    claims.setAudience(CLIENT_ID);
    claims.setSubject(subject);
    claims.setExpirationTime(NumericDate.fromSeconds(System.currentTimeMillis() / 1000 + 600));
    claims.setClaim("nonce", nonce);
    claims.setClaim("email", email);
    claims.setClaim("email_verified", true);
    RsaJsonWebKey other = RsaJwkGenerator.generateJwk(2048);
    other.setKeyId(key.get().getKeyId());
    tokens.put(code, sign(claims, other));
  }

  Map<String, String> lastTokenRequest() {
    return lastForm.get();
  }

  private static String sign(JwtClaims claims, RsaJsonWebKey signer) throws JoseException {
    JsonWebSignature jws = new JsonWebSignature();
    jws.setPayload(claims.toJson());
    jws.setKey(signer.getPrivateKey());
    jws.setKeyIdHeaderValue(signer.getKeyId());
    jws.setAlgorithmHeaderValue(AlgorithmIdentifiers.RSA_USING_SHA256);
    return jws.getCompactSerialization();
  }

  private void jwks(HttpExchange exchange) throws IOException {
    reads.incrementAndGet();
    respond(exchange, 200, new JsonWebKeySet(key.get()).toJson());
  }

  private void token(HttpExchange exchange) throws IOException {
    Map<String, String> form = new ConcurrentHashMap<>();
    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    for (String pair : body.split("&")) {
      String[] parts = pair.split("=", 2);
      form.put(
          URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
          URLDecoder.decode(parts.length > 1 ? parts[1] : "", StandardCharsets.UTF_8));
    }
    lastForm.set(form);
    String idToken = tokens.get(form.get("code"));
    boolean authentic =
        CLIENT_ID.equals(form.get("client_id"))
            && "test-client-secret".equals(form.get("client_secret"));
    if (idToken == null || !authentic) {
      respond(exchange, 400, "{\"error\": \"invalid_grant\"}");
    } else {
      respond(exchange, 200, "{\"access_token\": \"x\", \"id_token\": \"" + idToken + "\"}");
    }
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
