package no.sikt.nva.uac.migration.organisation;

import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_LABEL;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_REPLACEMENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import no.sikt.nva.uac.persistence.MigratedDatabase;
import no.sikt.nva.uac.shared.InvalidIdentifierException;
import no.sikt.nva.uac.shared.InvalidValueException;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UnitLoaderTest {

  private static final String TOP_UNIT_OF_UIO = "185.90.0.0";
  private static final String A_UNIT_WITHIN_UIO = "185.0.0.0";
  private static final String FACULTY = "185.15.0.0";
  private static final String NOT_STAGED = "185.99.0.0";
  private static final String ACRONYM_OF_UIO = "UiO";
  private static final String NORWAY = "NO";
  private static final String NORWEGIAN_BOKMAAL = "nb";
  private static final String ENGLISH = "en";
  private static final String ENGLISH_NAME_OF_UIO = "University of Oslo";
  private static final String TAG_LONGER_THAN_THE_COLUMN = "nb-aaaaaaaa-bbbbbbbb-cccccccc-dddddddd";
  private static final String REFUSAL = "refusal_for_this_test_only";
  private static final String GONE_UNIT = "209.3.3.0";
  private static final String SUCCESSOR = "209.3.2.0";
  private static final String REPLACED_AT = "2016-01-18T10:31:07";

  private static MigratedDatabase database;
  private DSLContext sql;
  private UnitLoader loader;

  @BeforeAll
  static void startDatabase() {
    database = MigratedDatabase.start();
  }

  @AfterAll
  static void stopDatabase() {
    database.close();
  }

  @BeforeEach
  void emptyStagingAndTarget() {
    sql = DSL.using(database.dataSource(), SQLDialect.POSTGRES);
    StagedUnits.createIn(sql);
    sql.deleteFrom(StagedUnits.UNIT_NAME).execute();
    sql.deleteFrom(StagedUnits.UNIT).execute();
    sql.deleteFrom(StagedUnits.UNIT_REPLACEMENT).execute();
    sql.deleteFrom(UNIT).execute();
    sql.deleteFrom(UNIT_REPLACEMENT).execute();
    sql.alterTable(UNIT).dropConstraintIfExists(REFUSAL).execute();
    loader = new UnitLoader(sql);
  }

  @Test
  void shouldReplaceTheUnitsTheTablesHeld() {
    loadedBefore(FACULTY, "Et fakultet");
    stageNamedUnit(TOP_UNIT_OF_UIO, null, null);

    loader.load();

    assertThat(loadedParents()).containsOnlyKeys(TOP_UNIT_OF_UIO);
  }

  @Test
  void shouldReplaceTheNamesOfAUnitThatStays() {
    loadedBefore(TOP_UNIT_OF_UIO, "Et gammelt navn");
    stageUnit(TOP_UNIT_OF_UIO, null, null);
    stageName(TOP_UNIT_OF_UIO, ENGLISH, ENGLISH_NAME_OF_UIO);

    loader.load();

    assertThat(loadedNamesOf(TOP_UNIT_OF_UIO))
        .containsExactly(Map.entry(ENGLISH, ENGLISH_NAME_OF_UIO));
  }

  @Test
  void shouldKeepWhatTheTablesHeldWhenNothingIsStaged() {
    loadedBefore(TOP_UNIT_OF_UIO, "Et navn som skal bli stående");

    var unitsAfterFailedLoad = unitsAfterFailedLoad();

    assertThat(unitsAfterFailedLoad).containsExactly(TOP_UNIT_OF_UIO);
  }

  @Test
  void shouldSayWhyALoadWithNothingStagedIsRefused() {
    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(UnitLoader.NOTHING_STAGED);
  }

  @Test
  void shouldKeepWhatTheTablesHeldWhenAnInsertFailsAfterTheDelete() {
    loadedBefore(A_UNIT_WITHIN_UIO, "En enhet");
    stageNamedUnit(TOP_UNIT_OF_UIO, null, null);
    stageNamedUnit(FACULTY, TOP_UNIT_OF_UIO, null);
    makeTheDatabaseRefuse(FACULTY);

    var unitsAfterFailedLoad = unitsAfterFailedLoad();

    assertThat(unitsAfterFailedLoad).containsExactly(A_UNIT_WITHIN_UIO);
  }

  @Test
  void shouldRejectMalformedStagedIdentifier() {
    stageUnit("185.015.0.0", null, null);
    stageNamedUnit(TOP_UNIT_OF_UIO, null, null);

    assertThatThrownBy(loader::load).isInstanceOf(InvalidIdentifierException.class);
  }

  @Test
  void shouldRejectStagedUnitWithoutAName() {
    stageUnit(FACULTY, null, null);

    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(UnitLoader.UNIT_WITHOUT_NAME + ": " + FACULTY);
  }

  @Test
  void shouldRejectStagedUnitWithoutACountry() {
    stageNamedUnit(FACULTY, null, null);
    stagedCountryOf(FACULTY, null);

    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(UnitLoader.UNIT_WITHOUT_COUNTRY + ": " + FACULTY);
  }

  @Test
  void shouldRejectStagedUnitWithoutAnActiveState() {
    stageNamedUnit(FACULTY, null, null);
    stagedActiveStateOf(FACULTY, null);

    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(UnitLoader.UNIT_WITHOUT_ACTIVE_STATE + ": " + FACULTY);
  }

  @Test
  void shouldRejectAStagedActiveStateOtherThanTrueOrFalse() {
    stageNamedUnit(FACULTY, null, null);
    stagedActiveStateOf(FACULTY, "J");

    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(UnitLoader.UNIT_WITHOUT_ACTIVE_STATE + ": " + FACULTY);
  }

  @Test
  void shouldRejectMalformedStagedCountry() {
    stageNamedUnit(FACULTY, null, null);
    stagedCountryOf(FACULTY, "no");

    assertThatThrownBy(loader::load).isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectStagedUnitThatIsItsOwnParent() {
    stageNamedUnit(FACULTY, FACULTY, null);

    assertThatThrownBy(loader::load).isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectStagedParentThatIsNotStagedItself() {
    stageNamedUnit(FACULTY, NOT_STAGED, null);

    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(UnitLoader.PARENT_NOT_STAGED + ": " + NOT_STAGED);
  }

  @Test
  void shouldRejectACycleOfParents() {
    stageNamedUnit(A_UNIT_WITHIN_UIO, FACULTY, null);
    stageNamedUnit(FACULTY, A_UNIT_WITHIN_UIO, null);

    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageMatching(
            Pattern.quote(UnitLoader.PARENTS_FORM_A_CYCLE + ": ")
                + "("
                + Pattern.quote(A_UNIT_WITHIN_UIO)
                + "|"
                + Pattern.quote(FACULTY)
                + ")");
  }

  @Test
  void shouldRejectACycleThatTheStartingUnitIsNotPartOf() {
    stageNamedUnit(TOP_UNIT_OF_UIO, A_UNIT_WITHIN_UIO, null);
    stageNamedUnit(A_UNIT_WITHIN_UIO, FACULTY, null);
    stageNamedUnit(FACULTY, A_UNIT_WITHIN_UIO, null);

    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageStartingWith(UnitLoader.PARENTS_FORM_A_CYCLE + ": ");
  }

  @Test
  void shouldWriteNothingWhenAnyStagedRowIsInvalid() {
    stageNamedUnit(TOP_UNIT_OF_UIO, null, null);
    stageNamedUnit(FACULTY, NOT_STAGED, null);

    var unitsAfterFailedLoad = unitsAfterFailedLoad();

    assertThat(unitsAfterFailedLoad).isEmpty();
  }

  @Test
  void shouldRejectAStagedLanguageTagLongerThanTheColumn() {
    stageNamedUnit(TOP_UNIT_OF_UIO, null, null);
    stageName(TOP_UNIT_OF_UIO, TAG_LONGER_THAN_THE_COLUMN, "Universitetet i Oslo");

    assertThatThrownBy(loader::load).isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldWriteNothingWhenAnInsertFailsAfterOthersSucceeded() {
    stageNamedUnit(TOP_UNIT_OF_UIO, null, null);
    stageNamedUnit(FACULTY, TOP_UNIT_OF_UIO, null);
    makeTheDatabaseRefuse(FACULTY);

    var unitsAfterFailedLoad = unitsAfterFailedLoad();

    assertThat(unitsAfterFailedLoad).isEmpty();
  }

  @Test
  void shouldLoadParentsBeforeChildrenWhateverTheOrderOrTheIdentifiers() {
    stageNamedUnit(FACULTY, A_UNIT_WITHIN_UIO, null);
    stageNamedUnit(A_UNIT_WITHIN_UIO, TOP_UNIT_OF_UIO, null);
    stageNamedUnit(TOP_UNIT_OF_UIO, null, ACRONYM_OF_UIO);

    loader.load();

    assertThat(loadedParents())
        .hasSize(3)
        .containsEntry(FACULTY, A_UNIT_WITHIN_UIO)
        .containsEntry(A_UNIT_WITHIN_UIO, TOP_UNIT_OF_UIO)
        .containsEntry(TOP_UNIT_OF_UIO, null);
  }

  @Test
  void shouldLoadTheAcronymWhereThereIsOne() {
    stageNamedUnit(TOP_UNIT_OF_UIO, null, ACRONYM_OF_UIO);
    stageNamedUnit(FACULTY, TOP_UNIT_OF_UIO, null);

    loader.load();

    assertThat(loadedAcronyms())
        .containsEntry(TOP_UNIT_OF_UIO, ACRONYM_OF_UIO)
        .containsEntry(FACULTY, null);
  }

  @Test
  void shouldLoadTheCountryOfEveryUnit() {
    stageNamedUnit(TOP_UNIT_OF_UIO, null, null);
    stageNamedUnit(FACULTY, TOP_UNIT_OF_UIO, null);

    loader.load();

    assertThat(loadedCountries())
        .containsExactlyInAnyOrderEntriesOf(Map.of(TOP_UNIT_OF_UIO, NORWAY, FACULTY, NORWAY));
  }

  @Test
  void shouldLoadWhetherEachUnitIsActive() {
    stageNamedUnit(TOP_UNIT_OF_UIO, null, null);
    stageNamedUnit(FACULTY, TOP_UNIT_OF_UIO, null);
    stagedActiveStateOf(FACULTY, "false");

    loader.load();

    assertThat(loadedActiveStates()).isEqualTo(Map.of(TOP_UNIT_OF_UIO, true, FACULTY, false));
  }

  @Test
  void shouldLoadEveryStagedNameInItsLanguage() {
    stageUnit(TOP_UNIT_OF_UIO, null, ACRONYM_OF_UIO);
    stageName(TOP_UNIT_OF_UIO, NORWEGIAN_BOKMAAL, "Universitetet i Oslo");
    stageName(TOP_UNIT_OF_UIO, ENGLISH, ENGLISH_NAME_OF_UIO);

    loader.load();

    assertThat(loadedNamesOf(TOP_UNIT_OF_UIO))
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(NORWEGIAN_BOKMAAL, "Universitetet i Oslo", ENGLISH, ENGLISH_NAME_OF_UIO));
  }

  @Test
  void shouldLoadEveryRowOfTheChangeLog() {
    stageNamedUnit(SUCCESSOR, null, null);
    stageReplacement(GONE_UNIT, SUCCESSOR, REPLACED_AT);

    loader.load();

    assertThat(loadedReplacements())
        .containsExactly(List.of(GONE_UNIT, SUCCESSOR, LocalDateTime.parse(REPLACED_AT)));
  }

  @Test
  void shouldReplaceTheChangeLogTheTableHeld() {
    stageNamedUnit(SUCCESSOR, null, null);
    stageReplacement(GONE_UNIT, SUCCESSOR, REPLACED_AT);
    sql.insertInto(
            UNIT_REPLACEMENT,
            UNIT_REPLACEMENT.IDENTIFIER,
            UNIT_REPLACEMENT.REPLACED_BY,
            UNIT_REPLACEMENT.REPLACED_AT)
        .values("1.0.0.0", "0.0.0.0", LocalDateTime.parse(REPLACED_AT))
        .execute();

    loader.load();

    assertThat(loadedReplacements())
        .containsExactly(List.of(GONE_UNIT, SUCCESSOR, LocalDateTime.parse(REPLACED_AT)));
  }

  @Test
  void shouldRejectAStagedReplacementWithoutATimeOfTheRequiredForm() {
    stageNamedUnit(SUCCESSOR, null, null);
    stageReplacement(GONE_UNIT, SUCCESSOR, "18.01.2016 10:31:07");

    assertThatThrownBy(loader::load)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(UnitLoader.REPLACEMENT_WITHOUT_TIME + ": " + GONE_UNIT);
  }

  @Test
  void shouldRejectAMalformedIdentifierInTheChangeLog() {
    stageNamedUnit(SUCCESSOR, null, null);
    stageReplacement("209.03.3.0", SUCCESSOR, REPLACED_AT);

    assertThatThrownBy(loader::load).isInstanceOf(InvalidIdentifierException.class);
  }

  /** A constraint the domain knows nothing of, so the insert fails after validation has passed. */
  private void makeTheDatabaseRefuse(String identifier) {
    sql.alterTable(UNIT)
        .add(DSL.constraint(REFUSAL).check(UNIT.IDENTIFIER.ne(identifier)))
        .execute();
  }

  private Set<String> unitsAfterFailedLoad() {
    try {
      loader.load();
    } catch (IllegalStateException | DataAccessException expected) {
      return sql.select(UNIT.IDENTIFIER).from(UNIT).fetchSet(UNIT.IDENTIFIER);
    }
    throw new AssertionError("The load should have failed");
  }

  private Map<String, String> loadedParents() {
    return sql.select(UNIT.IDENTIFIER, UNIT.PARENT_IDENTIFIER)
        .from(UNIT)
        .fetchMap(UNIT.IDENTIFIER, UNIT.PARENT_IDENTIFIER);
  }

  private Map<String, String> loadedAcronyms() {
    return sql.select(UNIT.IDENTIFIER, UNIT.ACRONYM)
        .from(UNIT)
        .fetchMap(UNIT.IDENTIFIER, UNIT.ACRONYM);
  }

  private Map<String, String> loadedCountries() {
    return sql.select(UNIT.IDENTIFIER, UNIT.COUNTRY)
        .from(UNIT)
        .fetchMap(UNIT.IDENTIFIER, UNIT.COUNTRY);
  }

  private Map<String, Boolean> loadedActiveStates() {
    return sql.select(UNIT.IDENTIFIER, UNIT.ACTIVE)
        .from(UNIT)
        .fetchMap(UNIT.IDENTIFIER, UNIT.ACTIVE);
  }

  private List<List<Object>> loadedReplacements() {
    return sql.select(
            UNIT_REPLACEMENT.IDENTIFIER, UNIT_REPLACEMENT.REPLACED_BY, UNIT_REPLACEMENT.REPLACED_AT)
        .from(UNIT_REPLACEMENT)
        .fetch(row -> List.of(row.value1(), row.value2(), row.value3()));
  }

  private void stageReplacement(String identifier, String replacedBy, String replacedAt) {
    sql.insertInto(
            StagedUnits.UNIT_REPLACEMENT,
            StagedUnits.IDENTIFIER,
            StagedUnits.REPLACED_BY,
            StagedUnits.REPLACED_AT)
        .values(identifier, replacedBy, replacedAt)
        .execute();
  }

  private Map<String, String> loadedNamesOf(String identifier) {
    return sql.select(UNIT_LABEL.LANGUAGE, UNIT_LABEL.TEXT)
        .from(UNIT_LABEL)
        .where(UNIT_LABEL.UNIT_IDENTIFIER.eq(identifier))
        .fetchMap(UNIT_LABEL.LANGUAGE, UNIT_LABEL.TEXT);
  }

  private void loadedBefore(String identifier, String name) {
    sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.COUNTRY, UNIT.ACTIVE)
        .values(identifier, NORWAY, true)
        .execute();
    sql.insertInto(UNIT_LABEL, UNIT_LABEL.UNIT_IDENTIFIER, UNIT_LABEL.LANGUAGE, UNIT_LABEL.TEXT)
        .values(identifier, NORWEGIAN_BOKMAAL, name)
        .execute();
  }

  private void stageNamedUnit(String identifier, String parent, String acronym) {
    stageUnit(identifier, parent, acronym);
    stageName(identifier, NORWEGIAN_BOKMAAL, "Enhet " + identifier);
  }

  private void stageUnit(String identifier, String parent, String acronym) {
    sql.insertInto(
            StagedUnits.UNIT,
            StagedUnits.IDENTIFIER,
            StagedUnits.PARENT_IDENTIFIER,
            StagedUnits.ACRONYM,
            StagedUnits.COUNTRY,
            StagedUnits.ACTIVE)
        .values(identifier, parent, acronym, NORWAY, "true")
        .execute();
  }

  private void stagedCountryOf(String identifier, String country) {
    sql.update(StagedUnits.UNIT)
        .set(StagedUnits.COUNTRY, country)
        .where(StagedUnits.IDENTIFIER.eq(identifier))
        .execute();
  }

  private void stagedActiveStateOf(String identifier, String state) {
    sql.update(StagedUnits.UNIT)
        .set(StagedUnits.ACTIVE, state)
        .where(StagedUnits.IDENTIFIER.eq(identifier))
        .execute();
  }

  private void stageName(String identifier, String language, String text) {
    sql.insertInto(
            StagedUnits.UNIT_NAME, StagedUnits.IDENTIFIER, StagedUnits.LANGUAGE, StagedUnits.TEXT)
        .values(identifier, language, text)
        .execute();
  }
}
