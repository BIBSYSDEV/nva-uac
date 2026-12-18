package no.sikt.nva.uac.persistence.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import java.util.stream.Stream;
import no.sikt.nva.uac.organisation.Succession.Reason;
import no.sikt.nva.uac.organisation.Succession.Successor;
import no.sikt.nva.uac.organisation.Succession.Unresolved;
import no.sikt.nva.uac.organisation.Unit;
import no.sikt.nva.uac.organisation.UnitIdentifier;
import no.sikt.nva.uac.persistence.MigratedDatabase;
import no.sikt.nva.uac.shared.CountryCode;
import no.sikt.nva.uac.shared.LanguageTag;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PostgresUnitRepositoryTest {

  private static final String UIO = "185.0.0.0";
  private static final String FACULTY = "185.15.0.0";
  private static final String DEPARTMENT = "185.15.2.0";
  private static final String CLOSED_FACULTY = "185.29.0.0";
  private static final String END_OF_CHAIN = "1900.0.0.0";
  private static final String IN_A_RING = "2057.96.0.0";
  private static final String UNKNOWN = "185.99.0.0";
  private static final LanguageTag ENGLISH = new LanguageTag("en");
  private static final LanguageTag NORWEGIAN_BOKMAAL = new LanguageTag("nb");

  private static MigratedDatabase database;
  private PostgresUnitRepository repository;
  private UnitRows rows;

  @BeforeAll
  static void startDatabase() {
    database = MigratedDatabase.start();
  }

  @AfterAll
  static void stopDatabase() {
    database.close();
  }

  @BeforeEach
  void seedHierarchy() {
    DSLContext sql = DSL.using(database.dataSource(), SQLDialect.POSTGRES);
    rows = new UnitRows(sql);
    repository = new PostgresUnitRepository(sql);
    rows.deleteAll();
    rows.institution(UIO, "UiO");
    rows.label(UIO, "nb", "Universitetet i Oslo");
    rows.label(UIO, "en", "University of Oslo");
    rows.unit(FACULTY, UIO);
    rows.label(FACULTY, "nb", "Det matematisk-naturvitenskapelige fakultet");
    rows.unit(DEPARTMENT, FACULTY);
    rows.inactiveUnit(CLOSED_FACULTY, UIO);
  }

  @Test
  void shouldRejectMissingContext() {
    DSLContext missing = null;

    assertThatThrownBy(() -> new PostgresUnitRepository(missing))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void shouldReturnEmptyWhenUnitIsUnknown() {
    var found = repository.find(UnitIdentifier.parse(UNKNOWN));

    assertThat(found).isEmpty();
  }

  @Test
  void shouldReturnInstitutionWithoutParent() {
    var found = repository.find(UnitIdentifier.parse(UIO));

    assertThat(found.flatMap(Unit::partOf)).isEmpty();
  }

  @Test
  void shouldReturnAcronymWhenPresent() {
    var found = repository.find(UnitIdentifier.parse(UIO));

    assertThat(found.flatMap(Unit::acronym)).contains("UiO");
  }

  @Test
  void shouldReturnTheCountry() {
    var found = repository.find(UnitIdentifier.parse(UIO));

    assertThat(found.map(Unit::country)).contains(new CountryCode("NO"));
  }

  @Test
  void shouldReturnAUnitThatIsActive() {
    var found = repository.find(UnitIdentifier.parse(FACULTY));

    assertThat(found.map(Unit::active)).contains(true);
  }

  @Test
  void shouldReturnAUnitThatIsNotActive() {
    var found = repository.find(UnitIdentifier.parse(CLOSED_FACULTY));

    assertThat(found.map(Unit::active)).contains(false);
  }

  @Test
  void shouldReturnLabelsInEveryLanguage() {
    var found = repository.find(UnitIdentifier.parse(UIO)).orElseThrow();

    assertThat(found.name().byLanguage())
        .containsOnlyKeys(ENGLISH, NORWEGIAN_BOKMAAL)
        .containsEntry(ENGLISH, "University of Oslo");
  }

  @Test
  void shouldReturnUnitWithItsParent() {
    var found = repository.find(UnitIdentifier.parse(FACULTY));

    assertThat(found.flatMap(Unit::partOf)).contains(UnitIdentifier.parse(UIO));
  }

  @Test
  void shouldReturnNoLabelsForUnitWithoutAny() {
    var found = repository.find(UnitIdentifier.parse(DEPARTMENT)).orElseThrow();

    assertThat(found.name().isEmpty()).isTrue();
  }

  @Test
  void shouldResolveTheParentChainUpToTheInstitution() {
    var department = repository.find(UnitIdentifier.parse(DEPARTMENT)).orElseThrow();

    var chain =
        Stream.iterate(Optional.of(department), Optional::isPresent, this::parentOf)
            .map(Optional::orElseThrow)
            .map(Unit::identifier)
            .map(UnitIdentifier::toString)
            .toList();

    assertThat(chain).containsExactly(DEPARTMENT, FACULTY, UIO);
  }

  @Test
  void shouldReadTheChangeLogThroughActiveUnitsToTheEnd() {
    rows.unit(END_OF_CHAIN, null);
    rows.unit("1900.10.0.0", END_OF_CHAIN);
    rows.replacement("5836.0.0.0", "1900.10.0.0");
    rows.replacement("1900.10.0.0", END_OF_CHAIN);

    var log = repository.changeLogFrom(UnitIdentifier.parse("5836.0.0.0"));

    assertThat(log.successionOf(UnitIdentifier.parse("5836.0.0.0")))
        .isEqualTo(new Successor(UnitIdentifier.parse(END_OF_CHAIN)));
  }

  @Test
  void shouldReadThatTheEndIsAUnitThatIsNotActive() {
    rows.replacement("209.3.3.0", CLOSED_FACULTY);

    var log = repository.changeLogFrom(UnitIdentifier.parse("209.3.3.0"));

    assertThat(log.successionOf(UnitIdentifier.parse("209.3.3.0")))
        .isEqualTo(new Unresolved(Reason.END_NOT_ACTIVE));
  }

  @Test
  void shouldReadThatTheEndIsNoUnit() {
    rows.replacement("305.0.0.0", "2057.91.0.0");

    var log = repository.changeLogFrom(UnitIdentifier.parse("305.0.0.0"));

    assertThat(log.successionOf(UnitIdentifier.parse("305.0.0.0")))
        .isEqualTo(new Unresolved(Reason.END_UNKNOWN));
  }

  @Test
  void shouldReadEveryTargetOfAStep() {
    rows.replacement("184.11.70.1", "184.11.70.0");
    rows.replacement("184.11.70.0", FACULTY);
    rows.replacement("184.11.70.0", DEPARTMENT);

    var log = repository.changeLogFrom(UnitIdentifier.parse("184.11.70.1"));

    assertThat(log.successionOf(UnitIdentifier.parse("184.11.70.1")))
        .isEqualTo(new Unresolved(Reason.SEVERAL_TARGETS));
  }

  @Test
  void shouldEndTheReadAtARing() {
    rows.replacement(IN_A_RING, "7600.0.0.0");
    rows.replacement("7600.0.0.0", IN_A_RING);

    var log = repository.changeLogFrom(UnitIdentifier.parse(IN_A_RING));

    assertThat(log.successionOf(UnitIdentifier.parse(IN_A_RING)))
        .isEqualTo(new Unresolved(Reason.RING));
  }

  private Optional<Unit> parentOf(Optional<Unit> unit) {
    return unit.flatMap(Unit::partOf).flatMap(repository::find);
  }
}
