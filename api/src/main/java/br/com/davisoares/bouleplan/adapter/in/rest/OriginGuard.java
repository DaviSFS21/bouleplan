package br.com.davisoares.bouleplan.adapter.in.rest;

import jakarta.inject.Singleton;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

/** CSRF defence on top of SameSite: unsafe methods must come from the web app's own origin. */
@Singleton
public class OriginGuard {

  private static final int HTTP_PORT = 80;
  private static final int HTTPS_PORT = 443;
  private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");

  private final String allowed;

  /** Reads the web app address the origin must match. */
  public OriginGuard(@ConfigProperty(name = "bouleplan.auth.app-base-url") String appBaseUrl) {
    this.allowed = originOf(appBaseUrl);
  }

  /** Answers 403 {@code auth.origin} when an unsafe request has a missing or foreign origin. */
  @ServerRequestFilter(preMatching = true)
  public Optional<Response> check(ContainerRequestContext request) {
    String origin = request.getHeaderString("Origin");
    String requested = origin == null ? "" : originOf(origin);
    boolean fine =
        SAFE.contains(request.getMethod()) || (!requested.isEmpty() && allowed.equals(requested));
    return fine ? Optional.empty() : Optional.of(forbidden());
  }

  private static Response forbidden() {
    return Response.status(Response.Status.FORBIDDEN)
        .type(Problem.MEDIA_TYPE)
        .entity(
            new Problem(
                "/problems/auth",
                "Forbidden origin",
                403,
                "The request does not come from the web app",
                "auth.origin"))
        .build();
  }

  private static int defaultPort(String scheme) {
    return "https".equals(scheme) ? HTTPS_PORT : HTTP_PORT;
  }

  static String originOf(String url) {
    String origin = "";
    try {
      URI uri = URI.create(url.strip());
      if (uri.getScheme() != null && uri.getHost() != null) {
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        int port = uri.getPort() == -1 ? defaultPort(scheme) : uri.getPort();
        origin = scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT) + ":" + port;
      }
    } catch (IllegalArgumentException e) {
      origin = "";
    }
    return origin;
  }
}
