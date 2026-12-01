package br.com.davisoares.bouleplan.adapter.in.rest;

import br.com.davisoares.bouleplan.application.port.in.EmailSignInUseCase;
import br.com.davisoares.bouleplan.application.port.in.GetAccountUseCase;
import br.com.davisoares.bouleplan.application.port.in.GoogleSignInUseCase;
import br.com.davisoares.bouleplan.application.port.in.SignInResult;
import br.com.davisoares.bouleplan.application.port.in.SignOutUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** REST adapter for signing in and out. */
@Path("/auth")
@Tag(name = "Auth")
public class AuthResource {

  private final EmailSignInUseCase emailSignIn;
  private final GoogleSignInUseCase googleSignIn;
  private final GetAccountUseCase getAccount;
  private final SignOutUseCase sessions;
  private final ClientAddresses clients;
  private final ObjectMapper objectMapper;

  /** Wires the inbound ports. */
  public AuthResource(
      EmailSignInUseCase emailSignIn,
      GoogleSignInUseCase googleSignIn,
      GetAccountUseCase getAccount,
      SignOutUseCase signOut,
      ClientAddresses clients,
      ObjectMapper objectMapper) {
    this.emailSignIn = emailSignIn;
    this.googleSignIn = googleSignIn;
    this.getAccount = getAccount;
    this.sessions = signOut;
    this.clients = clients;
    this.objectMapper = objectMapper;
  }

  /** Tells the sign-in page which methods exist. */
  @GET
  @Path("/config")
  @Produces(MediaType.APPLICATION_JSON)
  @Operation(operationId = "getAuthConfig", summary = "Sign-in methods this server offers")
  @APIResponse(
      responseCode = Responses.OK,
      description = "The configuration",
      content =
          @Content(
              mediaType = MediaType.APPLICATION_JSON,
              schema = @Schema(implementation = AuthConfigResponse.class)))
  public AuthConfigResponse config() {
    return new AuthConfigResponse(googleSignIn.enabled());
  }

  /** Sends a sign-in link and code when the address may sign in; always answers the same. */
  @POST
  @Path("/email/start")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  @Operation(
      operationId = "startEmailSignIn",
      summary = "Emails a one-time link and code; the answer never reveals whether one was sent")
  @RequestBody(
      required = true,
      content =
          @Content(
              mediaType = MediaType.APPLICATION_JSON,
              schema = @Schema(implementation = StartEmailRequest.class)))
  @APIResponse(
      responseCode = "202",
      description = "Accepted",
      content =
          @Content(
              mediaType = MediaType.APPLICATION_JSON,
              schema = @Schema(implementation = StartEmailResponse.class)))
  @APIResponse(
      responseCode = Responses.BAD_REQUEST,
      description = "Malformed request or an address that cannot be an email",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  @APIResponse(
      responseCode = Responses.TOO_MANY,
      description = "Too many attempts",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  public Response startEmail(String body, @Context HttpServerRequest request) {
    emailSignIn.start(AccountBodies.email(objectMapper, body), clients.of(request));
    return Response.accepted(new StartEmailResponse("accepted")).build();
  }

  /** Completes the email sign-in with the link token or the code. */
  @POST
  @Path("/email/verify")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  @Operation(
      operationId = "verifyEmailSignIn",
      summary = "Signs in with the emailed token, or with the email and the six-digit code")
  @RequestBody(
      required = true,
      content =
          @Content(
              mediaType = MediaType.APPLICATION_JSON,
              schema = @Schema(implementation = VerifyEmailRequest.class)))
  @APIResponse(
      responseCode = Responses.OK,
      description = "Signed in; the session cookie is set",
      content =
          @Content(
              mediaType = MediaType.APPLICATION_JSON,
              schema = @Schema(implementation = SignInResponse.class)))
  @APIResponse(
      responseCode = Responses.BAD_REQUEST,
      description = "Malformed request, or a token or code that is wrong or has expired",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  @APIResponse(
      responseCode = Responses.TOO_MANY,
      description = "Too many attempts",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  public Response verifyEmail(String body, @Context HttpServerRequest request) {
    AccountBodies.Verification verification = AccountBodies.verification(objectMapper, body);
    String client = clients.of(request);
    SignInResult result =
        verification.byLink()
            ? emailSignIn.verifyToken(verification.token(), client)
            : emailSignIn.verifyCode(verification.email(), verification.code(), client);
    return Response.ok(new SignInResponse(UserResponse.from(result.user()), result.created()))
        .header(HttpHeaders.SET_COOKIE, SessionCookies.sessionCookie(result.sessionToken()))
        .build();
  }

  /** The signed-in account. */
  @GET
  @Path("/me")
  @Produces(MediaType.APPLICATION_JSON)
  @Operation(operationId = "getCurrentUser", summary = "The signed-in account")
  @APIResponse(
      responseCode = Responses.OK,
      description = "The account",
      content =
          @Content(
              mediaType = MediaType.APPLICATION_JSON,
              schema = @Schema(implementation = UserResponse.class)))
  @APIResponse(
      responseCode = Responses.UNAUTHORIZED,
      description = "No valid session",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  public UserResponse me() {
    return UserResponse.from(getAccount.current());
  }

  /** Ends this session. */
  @POST
  @Path("/sign-out")
  @Operation(operationId = "signOut", summary = "Revokes this session and clears the cookie")
  @APIResponse(responseCode = "204", description = "Signed out")
  @APIResponse(
      responseCode = Responses.UNAUTHORIZED,
      description = "No valid session",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  public Response signOut(@CookieParam(SessionCookies.SESSION) String sessionToken) {
    sessions.signOut(sessionToken);
    return Response.noContent()
        .header(HttpHeaders.SET_COOKIE, SessionCookies.clearSessionCookie())
        .build();
  }

  /** Ends every session of the account. */
  @POST
  @Path("/sign-out-everywhere")
  @Operation(
      operationId = "signOutEverywhere",
      summary = "Revokes every session of the account and clears the cookie")
  @APIResponse(responseCode = "204", description = "Signed out everywhere")
  @APIResponse(
      responseCode = Responses.UNAUTHORIZED,
      description = "No valid session",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  public Response signOutEverywhere() {
    sessions.signOutEverywhere();
    return Response.noContent()
        .header(HttpHeaders.SET_COOKIE, SessionCookies.clearSessionCookie())
        .build();
  }
}
