package no.sikt.nva.uac.migration.organisation;

import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_REPLACEMENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import no.sikt.nva.uac.persistence.MigratedDatabase;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UnitReconciliationTest {

  private static final String UIO = "185.90.0.0";
  private static final String DISOWNED_UNIT = "185.0.0.0";
  private static final String FACULTY = "185.15.0.0";
  private static final String UNSTAGED_PARENT = "185.99.0.0";
  private static final String NAME_OF_UIO = "Universitetet i Oslo";
  private static final String LEADING_ZERO = "185.015.0.0";
  private static final String WITH_LETTERS = "185.0.0.0x";
  private static final String MASKED = "185.0.0.0?";
  private static final String REPLACED_AT = "2016-01-18T10:31:07";

  private static MigratedDatabase database;
  private DSLContext sql;
  private UnitReconciliation reconciliation;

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
    sql.deleteFrom(StagedUnits.UNIT_PART).execute();
    sql.deleteFrom(StagedUnits.UNIT).execute();
    sql.deleteFrom(StagedUnits.UNIT_REPLACEMENT).execute();
    sql.deleteFrom(UNIT).execute();
    sql.deleteFrom(UNIT_REPLACEMENT).execute();
    reconciliation = new UnitReconciliation(sql);
  }

  @Test
  void shouldRejectMissingContext() {
    DSLContext missing = null;

    assertThatThrownBy(() -> new UnitReconciliation(missing))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void shouldBeCleanWhenNothingIsStagedOrLoaded() {
    var report = reconciliation.report();

    assertThat(report.isClean()).isTrue();
  }

  @Test
  void shouldListStagedUnitsThatWereNotLoaded() {
    stageUnit(UIO, null);
    stageName(UIO, NAME_OF_UIO);

    var report = reconciliation.report();

    assertThat(report.unitsNotLoaded()).containsExactly(UIO);
  }

  @Test
  void shouldListParentsThatAreNotStaged() {
    stageUnit(FACULTY, UNSTAGED_PARENT);
    stageName(FACULTY, "Et fakultet");

    var report = reconciliation.report();

    assertThat(report.parentsNotStaged()).containsExactly(UNSTAGED_PARENT);
  }

  @Test
  void shouldListUnitsWithoutAnyName() {
    stageUnit(UIO, null);

    var report = reconciliation.report();

    assertThat(report.unitsWithoutName()).containsExactly(UIO);
  }

  @Test
  void shouldListUnitsWithoutACountry() {
    stageUnitWithoutCountry(UIO);
    stageName(UIO, NAME_OF_UIO);

    var report = reconciliation.report();

    assertThat(report.unitsWithoutCountry()).containsExactly(UIO);
  }

  @Test
  void shouldNotBeCleanWhenAUnitHasNoCountry() {
    stageUnitWithoutCountry(UIO);
    stageName(UIO, NAME_OF_UIO);

    var report = reconciliation.report();

    assertThat(report.isClean()).isFalse();
  }

  @Test
  void shouldListUnitsWithoutAnActiveState() {
    stageUnit(UIO, null);
    stageUnit(FACULTY, UIO);
    stagedActiveStateOf(UIO, null);
    stagedActiveStateOf(FACULTY, "J");

    var report = reconciliation.report();

    assertThat(report.unitsWithoutActiveState()).containsExactlyInAnyOrder(UIO, FACULTY);
  }

  @Test
  void shouldNotBeCleanWhenAUnitHasNoActiveState() {
    stageUnit(UIO, null);
    stageName(UIO, NAME_OF_UIO);
    new UnitLoader(sql).load();
    stagedActiveStateOf(UIO, "J");

    var report = reconciliation.report();

    assertThat(report.isClean()).isFalse();
  }

  @Test
  void shouldNotBeCleanWhenTheChangeLogIsNotLoaded() {
    stageUnit(UIO, null);
    stageName(UIO, NAME_OF_UIO);
    new UnitLoader(sql).load();
    stageReplacement(FACULTY, UIO, REPLACED_AT);

    var report = reconciliation.report();

    assertThat(report.isClean()).isFalse();
  }

  @Test
  void shouldListMaskedIdentifiersInTheChangeLogThatAreMalformed() {
    stageReplacement(LEADING_ZERO, WITH_LETTERS, REPLACED_AT);

    var report = reconciliation.report();

    assertThat(report.malformedReplacementIdentifiers())
        .containsExactlyInAnyOrder(LEADING_ZERO, MASKED);
  }

  @Test
  void shouldListReplacementsWithoutATime() {
    stageReplacement(FACULTY, UIO, null);
    stageReplacement(DISOWNED_UNIT, UIO, "18.01.2016");

    var report = reconciliation.report();

    assertThat(report.replacementsWithoutTime()).containsExactlyInAnyOrder(FACULTY, DISOWNED_UNIT);
  }

  @Test
  void shouldListNamesWithoutAUnit() {
    stageName(UIO, NAME_OF_UIO);

    var report = reconciliation.report();

    assertThat(report.namesWithoutUnit()).containsExactly(UIO);
  }

  @Test
  void shouldListMalformedIdentifiers() {
    stageUnit(LEADING_ZERO, null);
    stageUnit(UIO, null);

    var report = reconciliation.report();

    assertThat(report.malformedIdentifiers()).containsExactly(LEADING_ZERO);
  }

  @Test
  void shouldMaskWhatIsNotADigitOrADotInAMalformedIdentifier() {
    stageUnit(WITH_LETTERS, null);

    var report = reconciliation.report();

    assertThat(report.malformedIdentifiers()).containsExactly(MASKED);
  }

  @Test
  void shouldListChildrenWhoseParentDoesNotListThem() {
    stageUnit(UIO, null);
    stageUnit(DISOWNED_UNIT, UIO);
    stageUnit(FACULTY, UIO);
    stagePart(UIO, FACULTY);

    var report = reconciliation.report();

    assertThat(report.childrenNotListedByParent()).containsExactly(DISOWNED_UNIT);
  }

  @Test
  void shouldListListedChildrenThatClaimAnotherParentOrNone() {
    stageUnit(UIO, null);
    stageUnit(FACULTY, UNSTAGED_PARENT);
    stageUnit(DISOWNED_UNIT, null);
    stagePart(UIO, FACULTY);
    stagePart(UIO, DISOWNED_UNIT);

    var report = reconciliation.report();

    assertThat(report.listedChildrenClaimingAnotherParent())
        .containsExactlyInAnyOrder(UIO + " -> " + FACULTY, UIO + " -> " + DISOWNED_UNIT);
  }

  @Test
  void shouldNotBeCleanWhenAChildIsNotListedByItsParent() {
    stageUnit(UIO, null);
    stageName(UIO, NAME_OF_UIO);
    stageUnit(FACULTY, UIO);
    stageName(FACULTY, "Det matematisk-naturvitenskapelige fakultet");
    stagePart(UIO, FACULTY);
    stageUnit(DISOWNED_UNIT, UIO);
    stageName(DISOWNED_UNIT, "En enhet");
    new UnitLoader(sql).load();

    var report = reconciliation.report();

    assertThat(report.isClean()).isFalse();
  }

  @Test
  void shouldNotBeCleanWhenAListingIsNotClaimedByTheChild() {
    stageUnit(UIO, null);
    stageName(UIO, NAME_OF_UIO);
    stageUnit(FACULTY, UIO);
    stageName(FACULTY, "Det matematisk-naturvitenskapelige fakultet");
    stagePart(UIO, FACULTY);
    stagePart(UIO, DISOWNED_UNIT);
    new UnitLoader(sql).load();

    var report = reconciliation.report();

    assertThat(report.isClean()).isFalse();
  }

  @Test
  void shouldBeCleanAfterACompleteLoad() {
    stageUnit(UIO, null);
    stageName(UIO, NAME_OF_UIO);
    stageUnit(FACULTY, UIO);
    stageName(FACULTY, "Det matematisk-naturvitenskapelige fakultet");
    stagePart(UIO, FACULTY);
    new UnitLoader(sql).load();

    var report = reconciliation.report();

    assertThat(report.isClean()).isTrue();
  }

  @Test
  void shouldRenderCountsAndFindingsAsMarkdown() {
    stageUnit(FACULTY, UNSTAGED_PARENT);
    stagePart(UIO, DISOWNED_UNIT);

    var markdown = reconciliation.report().asMarkdown();

    assertThat(markdown)
        .contains("| Units | 1 | 0 |")
        .contains("Parents not staged: 1 (" + UNSTAGED_PARENT + ")")
        .contains("Units without a country: none")
        .contains("Units without an active state: none")
        .contains("| Replacements | 0 | 0 |")
        .contains("Replacements without a time: none")
        .contains("Children their parent does not list: 1 (" + FACULTY + ")")
        .contains(
            "Listed children claiming another parent: 1 (" + UIO + " -> " + DISOWNED_UNIT + ")")
        .contains("Not clean.");
  }

  private void stageUnit(String identifier, String parent) {
    sql.insertInto(
            StagedUnits.UNIT,
            StagedUnits.IDENTIFIER,
            StagedUnits.PARENT_IDENTIFIER,
            StagedUnits.COUNTRY,
            StagedUnits.ACTIVE)
        .values(identifier, parent, "NO", "true")
        .execute();
  }

  private void stageUnitWithoutCountry(String identifier) {
    sql.insertInto(StagedUnits.UNIT, StagedUnits.IDENTIFIER, StagedUnits.ACTIVE)
        .values(identifier, "true")
        .execute();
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

  private void stagedActiveStateOf(String identifier, String state) {
    sql.update(StagedUnits.UNIT)
        .set(StagedUnits.ACTIVE, state)
        .where(StagedUnits.IDENTIFIER.eq(identifier))
        .execute();
  }

  private void stageName(String identifier, String text) {
    sql.insertInto(
            StagedUnits.UNIT_NAME, StagedUnits.IDENTIFIER, StagedUnits.LANGUAGE, StagedUnits.TEXT)
        .values(identifier, "nb", text)
        .execute();
  }

  private void stagePart(String parent, String child) {
    sql.insertInto(StagedUnits.UNIT_PART, StagedUnits.LISTED_PARENT, StagedUnits.LISTED_CHILD)
        .values(parent, child)
        .execute();
  }
}
