package br.com.davisoares.bouleplan.adapter.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Body of {@code PATCH /account}. */
@Schema(name = "RenameAccountRequest")
public record RenameAccountRequest(
    @Schema(required = true, minLength = 1, maxLength = 120) String name) {}
