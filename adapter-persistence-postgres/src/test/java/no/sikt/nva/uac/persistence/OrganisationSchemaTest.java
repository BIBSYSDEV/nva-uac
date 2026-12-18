package no.sikt.nva.uac.persistence;

import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_LABEL;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_REPLACEMENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import no.sikt.nva.uac.shared.LanguageTag;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The schema must reject what the domain rejects, so the database never holds an invalid unit. */
class OrganisationSchemaTest {

  private static final String TOP_UNIT_OF_UIO = "185.90.0.0";
  private static final String A_UNIT_WITHIN_UIO = "185.0.0.0";
  private static final String FACULTY_AT_UIO = "185.15.0.0";
  private static final String NORWEGIAN_BOKMAAL = "nb";
  private static final String NAME = "Universitetet i Oslo";
  private static final String NORWAY = "NO";
  private static final String GONE_UNIT = "209.3.3.0";
  private static final String SUCCESSOR = "209.3.2.0";
  private static final LocalDateTime REPLACED_AT = LocalDateTime.of(2016, 1, 18, 10, 31, 7);

  private static MigratedDatabase database;
  private DSLContext sql;

  @BeforeAll
  static void startDatabase() {
    database = MigratedDatabase.start();
  }

  @AfterAll
  static void stopDatabase() {
    database.close();
  }

  @BeforeEach
  void emptyTables() {
    sql = DSL.using(database.dataSource(), SQLDialect.POSTGRES);
    sql.deleteFrom(UNIT).execute();
    sql.deleteFrom(UNIT_REPLACEMENT).execute();
  }

  @ParameterizedTest
  @ValueSource(strings = {"185", "+185.0.0.0", "007.0.0.0", "185.0.0.0 ", "1234567890.0.0.0"})
  void shouldRejectMalformedIdentifier(String malformed) {
    assertThatThrownBy(() -> insertRoot(malformed)).isInstanceOf(DataAccessException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "\t", "\n", " \t\r\n "})
  void shouldRejectBlankAcronym(String blank) {
    assertThatThrownBy(() ->
            sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.ACRONYM, UNIT.COUNTRY, UNIT.ACTIVE)
                .values(TOP_UNIT_OF_UIO, blank, NORWAY, true)
                .execute())
        .isInstanceOf(DataAccessException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "N", "no", "No", "N0", "ÆØ"})
  void shouldRejectMalformedCountry(String malformed) {
    assertThatThrownBy(() -> insertRootIn(TOP_UNIT_OF_UIO, malformed))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldRejectCountryLongerThanACode() {
    assertThatThrownBy(() -> insertRootIn(TOP_UNIT_OF_UIO, "NOR"))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldAcceptUnitInACountry() {
    insertRootIn(TOP_UNIT_OF_UIO, NORWAY);

    assertThat(sql.fetchValue(UNIT.COUNTRY)).isEqualTo("NO");
  }

  @Test
  void shouldRejectUnitWithoutCountry() {
    assertThatThrownBy(() ->
            sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.ACTIVE)
                .values(TOP_UNIT_OF_UIO, true)
                .execute())
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldAcceptUnitThatIsNotActive() {
    insertRootWithActiveState(TOP_UNIT_OF_UIO, false);

    assertThat(sql.fetchValue(UNIT.ACTIVE)).isFalse();
  }

  @Test
  void shouldRejectUnitWithoutActiveState() {
    assertThatThrownBy(() -> insertRootWithActiveState(TOP_UNIT_OF_UIO, null))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldRejectUnitWrittenWithoutTheActiveState() {
    assertThatThrownBy(() ->
            sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.COUNTRY)
                .values(TOP_UNIT_OF_UIO, NORWAY)
                .execute())
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldRejectUnitAsItsOwnParent() {
    assertThatThrownBy(() -> insertUnit(FACULTY_AT_UIO, FACULTY_AT_UIO))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldRejectUnknownParent() {
    assertThatThrownBy(() -> insertUnit(FACULTY_AT_UIO, TOP_UNIT_OF_UIO))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldAcceptAnyParentThatExistsWhateverTheIdentifiersLookLike() {
    insertRoot(TOP_UNIT_OF_UIO);
    insertUnit(A_UNIT_WITHIN_UIO, TOP_UNIT_OF_UIO);

    assertThat(sql.fetchCount(UNIT)).isEqualTo(2);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "NB", "en_GB", "nb1", "engl"})
  void shouldRejectMalformedLanguageTag(String malformed) {
    insertRoot(TOP_UNIT_OF_UIO);

    assertThatThrownBy(() -> insertLabel(TOP_UNIT_OF_UIO, malformed, NAME))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldGiveTheLanguageColumnTheWidthOfTheLongestLanguageTag() {
    var width = UNIT_LABEL.LANGUAGE.getDataType().length();

    assertThat(width).isEqualTo(LanguageTag.MAX_LENGTH);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "\t", "\n", " \t\r\n "})
  void shouldRejectBlankLabel(String blank) {
    insertRoot(TOP_UNIT_OF_UIO);

    assertThatThrownBy(() -> insertLabel(TOP_UNIT_OF_UIO, NORWEGIAN_BOKMAAL, blank))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldRejectTwoLabelsInTheSameLanguage() {
    insertRoot(TOP_UNIT_OF_UIO);
    insertLabel(TOP_UNIT_OF_UIO, NORWEGIAN_BOKMAAL, NAME);

    assertThatThrownBy(() -> insertLabel(TOP_UNIT_OF_UIO, NORWEGIAN_BOKMAAL, "Oslo"))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldAcceptRootWithUnitAndLabels() {
    insertRoot(TOP_UNIT_OF_UIO);
    insertUnit(FACULTY_AT_UIO, TOP_UNIT_OF_UIO);
    insertLabel(TOP_UNIT_OF_UIO, NORWEGIAN_BOKMAAL, NAME);
    insertLabel(FACULTY_AT_UIO, NORWEGIAN_BOKMAAL, "Det matematisk-naturvitenskapelige fakultet");

    assertThat(sql.fetchCount(UNIT_LABEL)).isEqualTo(2);
  }

  @Test
  void shouldDeleteLabelsWithTheirUnit() {
    insertRoot(TOP_UNIT_OF_UIO);
    insertLabel(TOP_UNIT_OF_UIO, NORWEGIAN_BOKMAAL, NAME);

    sql.deleteFrom(UNIT).where(UNIT.IDENTIFIER.eq(TOP_UNIT_OF_UIO)).execute();

    assertThat(sql.fetchCount(UNIT_LABEL)).isZero();
  }

  private void insertRoot(String identifier) {
    insertRootIn(identifier, NORWAY);
  }

  private void insertRootIn(String identifier, String country) {
    sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.COUNTRY, UNIT.ACTIVE)
        .values(identifier, country, true)
        .execute();
  }

  private void insertRootWithActiveState(String identifier, Boolean active) {
    sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.COUNTRY, UNIT.ACTIVE)
        .values(identifier, NORWAY, active)
        .execute();
  }

  private void insertUnit(String identifier, String parent) {
    sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.PARENT_IDENTIFIER, UNIT.COUNTRY, UNIT.ACTIVE)
        .values(identifier, parent, NORWAY, true)
        .execute();
  }

  @Test
  void shouldAcceptAReplacementBetweenIdentifiersThatAreNoUnits() {
    insertReplacement(GONE_UNIT, SUCCESSOR, REPLACED_AT);

    assertThat(sql.fetchCount(UNIT_REPLACEMENT)).isEqualTo(1);
  }

  @Test
  void shouldKeepTheTimeOfAReplacementToTheSecond() {
    insertReplacement(GONE_UNIT, SUCCESSOR, REPLACED_AT);

    assertThat(sql.fetchValue(UNIT_REPLACEMENT.REPLACED_AT)).isEqualTo(REPLACED_AT);
  }

  @ParameterizedTest
  @ValueSource(strings = {"209.3", "209.03.3.0", "209.3.3.0 "})
  void shouldRejectAReplacementOfAMalformedIdentifier(String malformed) {
    assertThatThrownBy(() -> insertReplacement(malformed, SUCCESSOR, REPLACED_AT))
        .isInstanceOf(DataAccessException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"209.3", "209.03.2.0", "209.3.2.0 "})
  void shouldRejectAReplacementByAMalformedIdentifier(String malformed) {
    assertThatThrownBy(() -> insertReplacement(GONE_UNIT, malformed, REPLACED_AT))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldRejectAReplacementOfAUnitByItself() {
    assertThatThrownBy(() -> insertReplacement(GONE_UNIT, GONE_UNIT, REPLACED_AT))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldRejectAReplacementWithoutATime() {
    assertThatThrownBy(() -> insertReplacement(GONE_UNIT, SUCCESSOR, null))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void shouldRejectTheSameReplacementTwice() {
    insertReplacement(GONE_UNIT, SUCCESSOR, REPLACED_AT);

    assertThatThrownBy(() -> insertReplacement(GONE_UNIT, SUCCESSOR, REPLACED_AT.plusDays(1)))
        .isInstanceOf(DataAccessException.class);
  }

  private void insertReplacement(String identifier, String replacedBy, LocalDateTime replacedAt) {
    sql.insertInto(
            UNIT_REPLACEMENT,
            UNIT_REPLACEMENT.IDENTIFIER,
            UNIT_REPLACEMENT.REPLACED_BY,
            UNIT_REPLACEMENT.REPLACED_AT)
        .values(identifier, replacedBy, replacedAt)
        .execute();
  }

  private void insertLabel(String unit, String language, String text) {
    sql.insertInto(UNIT_LABEL, UNIT_LABEL.UNIT_IDENTIFIER, UNIT_LABEL.LANGUAGE, UNIT_LABEL.TEXT)
        .values(unit, language, text)
        .execute();
  }
}
