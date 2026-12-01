package br.com.davisoares.bouleplan.adapter.in.rest;

import br.com.davisoares.bouleplan.domain.AppUser;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** JSON representation of the signed-in account. */
@Schema(
    name = "User",
    requiredProperties = {"id", "name", "email"})
public record UserResponse(UUID id, String name, String email) {

  /** Maps the entity at the REST boundary. */
  public static UserResponse from(AppUser user) {
    return new UserResponse(user.getId(), user.getName(), user.getEmail());
  }
}
