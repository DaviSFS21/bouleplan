package br.com.davisoares.bouleplan.adapter.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Body of a completed sign-in; {@code isNew} is true when the account was just created. */
@Schema(
    name = "SignIn",
    requiredProperties = {"user", "isNew"})
public record SignInResponse(UserResponse user, boolean isNew) {}
