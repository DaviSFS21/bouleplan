package br.com.davisoares.bouleplan.application.port.in;

import java.util.UUID;

/** A valid session; {@code renewed} tells the adapter to refresh the cookie's lifetime. */
public record AuthenticatedSession(UUID userId, boolean renewed) {}
