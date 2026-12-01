package br.com.davisoares.bouleplan.adapter.in.rest;

import io.vertx.ext.web.RoutingContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.HttpHeaders;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

/** Gives the browser the longer cookie lifetime when the session slid forward. */
public class SessionRenewalFilter {

  /** Adds the session cookie again unless the endpoint already set it, as sign-out does. */
  @ServerResponseFilter
  public void renew(ContainerResponseContext response, RoutingContext context) {
    Object token = context.get(SessionAuthenticationMechanism.RENEWED);
    if (token != null && !response.getHeaders().containsKey(HttpHeaders.SET_COOKIE)) {
      response
          .getHeaders()
          .add(HttpHeaders.SET_COOKIE, SessionCookies.sessionCookie(token.toString()));
    }
  }
}
