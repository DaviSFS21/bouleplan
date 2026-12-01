package br.com.davisoares.bouleplan.adapter.in.rest;

import br.com.davisoares.bouleplan.application.port.in.DeleteAccountUseCase;
import br.com.davisoares.bouleplan.application.port.in.UpdateAccountUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** REST adapter for the signed-in account. */
@Path("/account")
@Tag(name = "Account")
public class AccountResource {

  private final UpdateAccountUseCase updateAccount;
  private final DeleteAccountUseCase deleteAccount;
  private final ObjectMapper objectMapper;

  /** Wires the inbound ports. */
  public AccountResource(
      UpdateAccountUseCase updateAccount,
      DeleteAccountUseCase deleteAccount,
      ObjectMapper objectMapper) {
    this.updateAccount = updateAccount;
    this.deleteAccount = deleteAccount;
    this.objectMapper = objectMapper;
  }

  /** Renames the account. */
  @PATCH
  @Consumes({"application/merge-patch+json", MediaType.APPLICATION_JSON})
  @Produces(MediaType.APPLICATION_JSON)
  @Operation(operationId = "updateAccount", summary = "Renames the account")
  @RequestBody(
      required = true,
      content = {
        @Content(
            mediaType = "application/merge-patch+json",
            schema = @Schema(implementation = RenameAccountRequest.class)),
        @Content(
            mediaType = MediaType.APPLICATION_JSON,
            schema = @Schema(implementation = RenameAccountRequest.class))
      })
  @APIResponse(
      responseCode = Responses.OK,
      description = "The updated account",
      content =
          @Content(
              mediaType = MediaType.APPLICATION_JSON,
              schema = @Schema(implementation = UserResponse.class)))
  @APIResponse(
      responseCode = Responses.BAD_REQUEST,
      description = "Rule violation or malformed request",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  @APIResponse(
      responseCode = Responses.UNAUTHORIZED,
      description = "No valid session",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  public UserResponse update(String body) {
    return UserResponse.from(updateAccount.rename(AccountBodies.name(objectMapper, body)));
  }

  /** Deactivates the account now; its data is purged after 30 days. */
  @DELETE
  @Operation(
      operationId = "deleteAccount",
      summary = "Deactivates the account, revokes its sessions and purges it after 30 days")
  @APIResponse(responseCode = "204", description = "Deletion requested")
  @APIResponse(
      responseCode = Responses.UNAUTHORIZED,
      description = "No valid session",
      content =
          @Content(
              mediaType = Problem.MEDIA_TYPE,
              schema = @Schema(implementation = Problem.class)))
  public Response delete() {
    deleteAccount.requestDeletion();
    return Response.noContent()
        .header(HttpHeaders.SET_COOKIE, SessionCookies.clearSessionCookie())
        .build();
  }
}
