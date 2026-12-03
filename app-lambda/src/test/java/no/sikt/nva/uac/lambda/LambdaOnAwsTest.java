package no.sikt.nva.uac.lambda;

import static io.restassured.RestAssured.given;
import static no.sikt.nva.uac.lambda.UnderTheBasePath.BASE_PATH;
import static no.sikt.nva.uac.testing.MockIssuer.tokenForAnotherClient;
import static no.sikt.nva.uac.testing.MockIssuer.tokenWithScopes;
import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.specification.RequestSpecification;
import no.sikt.nva.uac.http.security.Scopes;
import org.junit.jupiter.api.Test;

/**
 * Who gets in to the function as every AWS environment runs it, where the gateway has no authoriser
 * (ADR 0006): nobody without a token from the backend client, on any path it serves. The paths are
 * written out in full, with the base path in front, as API Gateway sends them from the shared
 * domain.
 */
@QuarkusTest
@TestProfile(DeployedOnAws.class)
class LambdaOnAwsTest {

  private static final int OK = 200;
  private static final int UNAUTHORIZED = 401;
  private static final int NOT_FOUND = 404;

  @Test
  void shouldServeTheOpenApiDocumentToTheBackendClient() {
    var response = asTheBackendClient().when().get(BASE_PATH + "/q/openapi");

    assertThat(response.statusCode()).isEqualTo(OK);
  }

  @Test
  void shouldServeNothingOutsideTheBasePath() {
    var response = asTheBackendClient().when().get("/q/openapi");

    assertThat(response.statusCode()).isEqualTo(NOT_FOUND);
  }

  @Test
  void shouldRefuseTheHealthCheckWithoutToken() {
    var response = fromTheGateway().when().get(BASE_PATH + "/q/health");

    assertThat(response.statusCode()).isEqualTo(UNAUTHORIZED);
  }

  @Test
  void shouldRefuseTheOpenApiDocumentWithoutToken() {
    var response = fromTheGateway().when().get(BASE_PATH + "/q/openapi");

    assertThat(response.statusCode()).isEqualTo(UNAUTHORIZED);
  }

  @Test
  void shouldRefuseATokenIssuedToAnotherClient() {
    var response =
        fromTheGateway()
            .auth()
            .oauth2(tokenForAnotherClient(Scopes.ORGANISATION_READ))
            .when()
            .get(BASE_PATH + "/organisations/185.0.0.0");

    assertThat(response.statusCode()).isEqualTo(UNAUTHORIZED);
  }

  /** A request whose path is taken as written; Quarkus would otherwise add the root path. */
  private static RequestSpecification fromTheGateway() {
    return given().basePath("");
  }

  private static RequestSpecification asTheBackendClient() {
    return fromTheGateway().auth().oauth2(tokenWithScopes());
  }
}
