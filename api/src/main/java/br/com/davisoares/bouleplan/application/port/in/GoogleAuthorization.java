package br.com.davisoares.bouleplan.application.port.in;

/** Where to send the browser, and the value of the short-lived cookie that binds the flow to it. */
public record GoogleAuthorization(String redirectUrl, String stateCookie) {}
