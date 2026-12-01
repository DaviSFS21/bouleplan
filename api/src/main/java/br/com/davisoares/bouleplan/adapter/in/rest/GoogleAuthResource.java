package br.com.davisoares.bouleplan.adapter.in.rest;

import br.com.davisoares.bouleplan.application.port.in.GoogleAuthorization;
import br.com.davisoares.bouleplan.application.port.in.GoogleSignInUseCase;
import br.com.davisoares.bouleplan.application.port.in.SignInResult;
import br.com.davisoares.bouleplan.application.port.in.SignUpNotAllowedException;
import br.com.davisoares.bouleplan.domain.UrlText;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.logging.Logger;

/** REST adapter for the Google sign-in redirects; it answers 404 when Google is not configured. */
@Path("/auth/google")
@Tag(name = "Auth")
public class GoogleAuthResource {

  private static final Logger LOG = Logger.getLogger(GoogleAuthResource.class);

  private final GoogleSignInUseCase googleSignIn;
  private final String appBaseUrl;

  /** Wires the inbound port and the web app address the browser returns to. */
  public GoogleAuthResource(
      GoogleSignInUseCase googleSignIn,
      @ConfigProperty(name = "bouleplan.auth.app-base-url") String appBaseUrl) {
    this.googleSignIn = googleSignIn;
    this.appBaseUrl = UrlText.withoutTrailingSlashes(appBaseUrl);
  }

  /** Sends the browser to Google. */
  @GET
  @Path("/start")
  @Operation(operationId = "startGoogleSignIn", summary = "Redirects to Google to sign in")
  @APIResponse(responseCode = "302", description = "Redirect to Google")
  @APIResponse(responseCode = Responses.NOT_FOUND, description = "Google sign-in is not enabled")
  public Response start() {
    requireEnabled();
    GoogleAuthorization authorization = googleSignIn.begin();
    return Response.status(Response.Status.FOUND)
        .location(URI.create(authorization.redirectUrl()))
        .header(HttpHeaders.SET_COOKIE, SessionCookies.oauthCookie(authorization.stateCookie()))
        .build();
  }

  /** Where Google sends the browser back to. */
  @GET
  @Path("/callback")
  @Operation(
      operationId = "finishGoogleSignIn",
      summary = "Completes the Google sign-in and redirects into the app")
  @APIResponse(
      responseCode = "302",
      description = "Redirect to the app, or to the sign-in page with an error")
  @APIResponse(responseCode = Responses.NOT_FOUND, description = "Google sign-in is not enabled")
  public Response callback(
      @QueryParam("code") String code,
      @QueryParam("state") String state,
      @QueryParam("error") String error,
      @CookieParam(SessionCookies.OAUTH) String stateCookie) {
    requireEnabled();
    Response response;
    if (error == null) {
      response = complete(code, state, stateCookie);
    } else {
      response = redirect("/entrar?erro=google");
    }
    return response;
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException") // see the comment in the catch
  private Response complete(String code, String state, String stateCookie) {
    Response response;
    try {
      SignInResult result = googleSignIn.complete(code, state, stateCookie);
      response =
          Response.status(Response.Status.FOUND)
              .location(URI.create(appBaseUrl + "/"))
              .header(HttpHeaders.SET_COOKIE, SessionCookies.sessionCookie(result.sessionToken()))
              .header(HttpHeaders.SET_COOKIE, SessionCookies.clearOauthCookie())
              .build();
    } catch (SignUpNotAllowedException e) {
      response = redirect("/entrar?erro=convite");
    } catch (RuntimeException e) {
      // Whatever goes wrong, the browser must land on the sign-in page, not on an error page.
      LOG.warn("Google sign-in failed", e);
      response = redirect("/entrar?erro=google");
    }
    return response;
  }

  private Response redirect(String path) {
    return Response.status(Response.Status.FOUND)
        .location(URI.create(appBaseUrl + path))
        .header(HttpHeaders.SET_COOKIE, SessionCookies.clearOauthCookie())
        .build();
  }

  private void requireEnabled() {
    if (!googleSignIn.enabled()) {
      throw new NotFoundException();
    }
  }
}
