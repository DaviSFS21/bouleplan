package br.com.davisoares.bouleplan.adapter.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** What the sign-in page needs to know before it renders. */
@Schema(
    name = "AuthConfig",
    requiredProperties = {"googleEnabled"})
public record AuthConfigResponse(boolean googleEnabled) {}
