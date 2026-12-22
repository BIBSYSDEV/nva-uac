package no.sikt.nva.uac.component.organisation;

import static io.restassured.RestAssured.given;
import static no.sikt.nva.uac.testing.MockIssuer.tokenWithScopes;
import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.arc.Arc;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.oidc.server.OidcWiremockTestResource;
import java.util.Map;
import no.sikt.nva.uac.persistence.organisation.UnitRows;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** GET /organisations/{identifier}: one unit, looked up by its dotted identifier. */
@QuarkusTest
@QuarkusTestResource(OidcWiremockTestResource.class)
class OrganisationByIdentifierTest {

  private static final String ORGANISATION = "/organisations/{identifier}";
  private static final String UIO = "185.0.0.0";
  private static final String UIO_ACRONYM = "UiO";
  private static final String FACULTY = "185.15.0.0";
  private static final String CLOSED_FACULTY = "185.29.0.0";
  private static final String UNKNOWN = "185.99.0.0";
  private static final String MALFORMED = "185.15";
  // Written out as the contract names it, so a changed constant in the adapter fails here
  private static final String READ_SCOPE = "uac/organisation.read";
  private static final String UNRELATED_SCOPE = "uac/project.read";
  private static final String NORWAY = "NO";
  private static final String READER = tokenWithScopes(READ_SCOPE);
  private static final String WHOLE_BODY = "$";
  private static final int BAD_REQUEST = 400;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;

  private UnitRows units;

  @BeforeEach
  void startWithoutUnits() {
    units = new UnitRows(Arc.container().instance(DSLContext.class).get());
    units.deleteAll();
  }

  @Test
  void shouldAnswerWithAUnitItsParentAndItsCountry() {
    units.institution(UIO, UIO_ACRONYM);
    units.unit(FACULTY, UIO);
    units.label(FACULTY, "en", "Faculty of Mathematics and Natural Sciences");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, FACULTY);

    assertThat(response.jsonPath().getMap(WHOLE_BODY))
        .isEqualTo(
            Map.of(
                "id", FACULTY,
                "name", Map.of("en", "Faculty of Mathematics and Natural Sciences"),
                "partOf", UIO,
                "country", NORWAY,
                "active", true));
  }

  @Test
  void shouldAnswerAUnitThatIsNotActive() {
    units.institution(UIO, UIO_ACRONYM);
    units.inactiveUnit(CLOSED_FACULTY, UIO);
    units.label(CLOSED_FACULTY, "nb", "Et fakultet som er lagt ned");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, CLOSED_FACULTY);

    assertThat(response.jsonPath().getMap(WHOLE_BODY))
        .isEqualTo(
            Map.of(
                "id", CLOSED_FACULTY,
                "name", Map.of("nb", "Et fakultet som er lagt ned"),
                "partOf", UIO,
                "country", NORWAY,
                "active", false));
  }

  @Test
  void shouldAnswerWithAnInstitutionAndItsAcronym() {
    units.institution(UIO, UIO_ACRONYM);
    units.label(UIO, "nb", "Universitetet i Oslo");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, UIO);

    assertThat(response.jsonPath().getMap(WHOLE_BODY))
        .isEqualTo(
            Map.of(
                "id", UIO,
                "name", Map.of("nb", "Universitetet i Oslo"),
                "acronym", UIO_ACRONYM,
                "country", NORWAY,
                "active", true));
  }

  @Test
  void shouldAnswerNotFoundForAnUnknownUnit() {
    units.institution(UIO, UIO_ACRONYM);

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, UNKNOWN);

    assertThat(response.statusCode()).isEqualTo(NOT_FOUND);
  }

  @Test
  void shouldAnswerBadRequestForAMalformedIdentifier() {
    var response = given().auth().oauth2(READER).when().get(ORGANISATION, MALFORMED);

    assertThat(response.statusCode()).isEqualTo(BAD_REQUEST);
  }

  @Test
  void shouldAnswerForbiddenWithoutTheReadScope() {
    units.institution(UIO, UIO_ACRONYM);
    var token = tokenWithScopes(UNRELATED_SCOPE);

    var response = given().auth().oauth2(token).when().get(ORGANISATION, UIO);

    assertThat(response.statusCode()).isEqualTo(FORBIDDEN);
  }
}
