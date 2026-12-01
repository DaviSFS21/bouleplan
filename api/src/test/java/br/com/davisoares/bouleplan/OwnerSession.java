package br.com.davisoares.bouleplan;

import io.quarkus.test.junit.callback.QuarkusTestBeforeEachCallback;
import io.quarkus.test.junit.callback.QuarkusTestMethodContext;
import io.restassured.RestAssured;
import java.util.List;

/**
 * Gives every REST call of a test the owner's session, unless the test or its class is {@link
 * Anonymous} and sends its own credentials.
 */
public class OwnerSession implements QuarkusTestBeforeEachCallback {

  @Override
  public void beforeEach(QuarkusTestMethodContext context) {
    boolean own =
        context.getTestMethod().isAnnotationPresent(Anonymous.class)
            || context.getTestInstance().getClass().isAnnotationPresent(Anonymous.class);
    TestClock.reset();
    if (own) {
      RestAssured.replaceFiltersWith(List.of());
    } else {
      TestUsers.ensureOwnerSession();
      RestAssured.replaceFiltersWith(List.of(TestUsers.ownerFilter()));
    }
  }
}
