package br.com.davisoares.bouleplan.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.davisoares.bouleplan.domain.InvalidInitiativeException;
import jakarta.ws.rs.NotFoundException;
import org.jboss.resteasy.reactive.RestResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProblemExceptionMappersTest {

  private final ProblemExceptionMappers mappers = new ProblemExceptionMappers();

  @Test
  @DisplayName("an unexpected exception becomes a 500 that does not leak its message")
  void internalDoesNotLeak() {
    RestResponse<Problem> response = mappers.internal(new IllegalStateException("secret detail"));

    assertThat(response.getStatus()).isEqualTo(500);
    assertThat(response.getMediaType().toString()).isEqualTo("application/problem+json");
    assertThat(response.getEntity().type()).isEqualTo("/problems/internal");
    assertThat(response.getEntity().status()).isEqualTo(500);
    assertThat(response.getEntity().detail()).doesNotContain("secret");
    assertThat(response.getEntity().code()).isEqualTo("internal");
  }

  @Test
  @DisplayName("a domain violation becomes a 400 carrying the rule message")
  void invalidInitiative() {
    RestResponse<Problem> response =
        mappers.ruleViolation(
            new InvalidInitiativeException("initiative.name.blank", "Name must not be blank"));

    assertThat(response.getStatus()).isEqualTo(400);
    assertThat(response.getEntity().type()).isEqualTo("/problems/rule-violation");
    assertThat(response.getEntity().detail()).isEqualTo("Name must not be blank");
    assertThat(response.getEntity().code()).isEqualTo("initiative.name.blank");
  }

  @Test
  @DisplayName("a JAX-RS web exception keeps its status")
  void webApplicationExceptionKeepsStatus() {
    RestResponse<Problem> response = mappers.webApplication(new NotFoundException());

    assertThat(response.getStatus()).isEqualTo(404);
    assertThat(response.getEntity().status()).isEqualTo(404);
    assertThat(response.getEntity().type()).isEqualTo("/problems/http-error");
    assertThat(response.getEntity().code()).isEqualTo("http.404");
  }

  @Test
  @DisplayName("a missing session becomes 401 auth.required")
  void authenticationRequired() {
    RestResponse<Problem> response =
        mappers.authenticationRequired(
            new br.com.davisoares.bouleplan.application.port.in.AuthenticationRequiredException());

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getEntity().code()).isEqualTo("auth.required");
    assertThat(response.getEntity().type()).isEqualTo("/problems/auth");
  }

  @Test
  @DisplayName("too many attempts become 429 auth.rate-limited")
  void rateLimited() {
    RestResponse<Problem> response =
        mappers.rateLimited(
            new br.com.davisoares.bouleplan.application.port.in.RateLimitedException());

    assertThat(response.getStatus()).isEqualTo(429);
    assertThat(response.getEntity().code()).isEqualTo("auth.rate-limited");
  }
}
