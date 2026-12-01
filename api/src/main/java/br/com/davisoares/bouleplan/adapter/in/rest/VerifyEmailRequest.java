package br.com.davisoares.bouleplan.adapter.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Body of {@code POST /auth/email/verify}: either {@code token}, or {@code email} and {@code code}.
 */
@Schema(name = "VerifyEmailRequest")
public record VerifyEmailRequest(
    @Schema(description = "Token of the emailed link") String token,
    @Schema(description = "With code: the address the code was sent to", maxLength = 254)
        String email,
    @Schema(description = "The six-digit code", pattern = "^[0-9]{6}$") String code) {}
