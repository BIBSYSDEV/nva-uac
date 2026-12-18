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
  private static final String REPLACED_UNIT = "5836.0.0.0";
  private static final String END_OF_CHAIN = "1900.0.0.0";
  private static final String GONE_UNIT = "209.3.3.0";
  private static final String ITS_SUCCESSOR = "209.3.2.0";
  private static final String REPLACED_BY = "replacedBy";
  private static final String NAME = "name";
  private static final String COUNTRY = "country";
  private static final String ACTIVE = "active";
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
                "id",
                FACULTY,
                NAME,
                Map.of("en", "Faculty of Mathematics and Natural Sciences"),
                "partOf",
                UIO,
                COUNTRY,
                NORWAY,
                ACTIVE,
                true));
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
                "id",
                CLOSED_FACULTY,
                NAME,
                Map.of("nb", "Et fakultet som er lagt ned"),
                "partOf",
                UIO,
                COUNTRY,
                NORWAY,
                ACTIVE,
                false));
  }

  @Test
  void shouldAnswerAUnitThatIsNotActiveWithTheEndOfItsChain() {
    units.unit(END_OF_CHAIN, null);
    units.unit("1900.10.0.0", END_OF_CHAIN);
    units.inactiveUnit(REPLACED_UNIT, null);
    units.label(REPLACED_UNIT, "nb", "En erstattet enhet");
    units.replacement(REPLACED_UNIT, "1900.10.0.0");
    units.replacement("1900.10.0.0", END_OF_CHAIN);

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, REPLACED_UNIT);

    assertThat(response.jsonPath().getMap(WHOLE_BODY))
        .isEqualTo(
            Map.of(
                "id",
                REPLACED_UNIT,
                NAME,
                Map.of("nb", "En erstattet enhet"),
                COUNTRY,
                NORWAY,
                ACTIVE,
                false,
                REPLACED_BY,
                END_OF_CHAIN));
  }

  @Test
  void shouldAnswerAnActiveUnitWithoutTheSuccessorItsRowNames() {
    units.unit("185.88.0.4", null);
    units.unit("185.17.5.14", null);
    units.replacement("185.88.0.4", "185.17.5.14");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, "185.88.0.4");

    assertThat(response.jsonPath().getMap(WHOLE_BODY)).doesNotContainKey(REPLACED_BY);
  }

  @Test
  void shouldAnswerAUnitThatIsGoneWithItsSuccessorOnly() {
    units.unit(ITS_SUCCESSOR, null);
    units.replacement(GONE_UNIT, ITS_SUCCESSOR);

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, GONE_UNIT);

    assertThat(response.jsonPath().getMap(WHOLE_BODY))
        .isEqualTo(Map.of("id", GONE_UNIT, ACTIVE, false, REPLACED_BY, ITS_SUCCESSOR));
  }

  @Test
  void shouldAnswerNotFoundForAUnitThatIsGoneWithSeveralTargets() {
    units.unit("184.11.21.0", null);
    units.unit("184.11.0.0", null);
    units.replacement("184.11.70.0", "184.11.21.0");
    units.replacement("184.11.70.0", "184.11.0.0");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, "184.11.70.0");

    assertThat(response.statusCode()).isEqualTo(NOT_FOUND);
  }

  @Test
  void shouldAnswerNotFoundForAUnitThatIsGoneInARing() {
    units.unit("186.31.16.22", null);
    units.replacement("186.16.0.0", "186.31.16.22");
    units.replacement("186.31.16.22", "186.16.0.0");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, "186.16.0.0");

    assertThat(response.statusCode()).isEqualTo(NOT_FOUND);
  }

  @Test
  void shouldAnswerNotFoundWhenTheChainEndsInAnUnknownUnit() {
    units.replacement("305.0.0.0", "2057.91.0.0");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, "305.0.0.0");

    assertThat(response.statusCode()).isEqualTo(NOT_FOUND);
  }

  @Test
  void shouldAnswerNotFoundWhenTheChainEndsInAUnitThatIsNotActive() {
    // Made up, after a chain of 1615.10.10.0 in production that ends in a unit that is not listed
    units.inactiveUnit("1615.10.0.0", null);
    units.replacement("1615.10.10.0", "1615.10.0.0");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, "1615.10.10.0");

    assertThat(response.statusCode()).isEqualTo(NOT_FOUND);
  }

  @Test
  void shouldAnswerWithAnInstitutionAndItsAcronym() {
    units.institution(UIO, UIO_ACRONYM);
    units.label(UIO, "nb", "Universitetet i Oslo");

    var response = given().auth().oauth2(READER).when().get(ORGANISATION, UIO);

    assertThat(response.jsonPath().getMap(WHOLE_BODY))
        .isEqualTo(
            Map.of(
                "id",
                UIO,
                NAME,
                Map.of("nb", "Universitetet i Oslo"),
                "acronym",
                UIO_ACRONYM,
                COUNTRY,
                NORWAY,
                ACTIVE,
                true));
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
