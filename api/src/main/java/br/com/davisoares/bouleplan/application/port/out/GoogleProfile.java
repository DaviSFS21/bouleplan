package br.com.davisoares.bouleplan.application.port.out;

/** The verified claims of a Google ID token. */
public record GoogleProfile(String subject, String email, boolean emailVerified, String name) {}
