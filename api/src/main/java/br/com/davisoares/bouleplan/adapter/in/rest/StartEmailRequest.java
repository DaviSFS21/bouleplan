package br.com.davisoares.bouleplan.adapter.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Body of {@code POST /auth/email/start}. */
@Schema(name = "StartEmailRequest")
public record StartEmailRequest(@Schema(required = true, maxLength = 254) String email) {}
