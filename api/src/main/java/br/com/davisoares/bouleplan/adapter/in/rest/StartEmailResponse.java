package br.com.davisoares.bouleplan.adapter.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** The same answer whether or not an email was sent. */
@Schema(
    name = "StartEmailResponse",
    requiredProperties = {"status"})
public record StartEmailResponse(@Schema(examples = "accepted") String status) {}
