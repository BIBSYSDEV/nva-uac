package no.sikt.nva.uac.migration.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import no.sikt.nva.uac.persistence.MigratedDatabase;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StageUnitsTest {

  private static final String UIO = "185.90.0.0";
  private static final String FACULTY = "185.15.0.0";
  private static final String UNITS = "unit.csv";
  private static final String NAMES = "unit_name.csv";
  private static final String PARTS = "unit_part.csv";
  private static final String REPLACEMENTS = "unit_replacement.csv";
  private static final String REPLACED_AT = "2016-01-18T10:31:07";
  private static final String UNIT_HEADER = "identifier,parent_identifier,acronym,country,active";
  private static final String NAME_HEADER = "identifier,language,text";
  private static final String STAGING = "staging";
  private static final String DATABASE_DOWN = "The database is down";
  private static final PrintStream DISCARDED =
      new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);

  private static MigratedDatabase database;
  @TempDir private Path extract;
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
  void stageAnExtractOfTwoUnits() throws IOException {
    sql = DSL.using(database.dataSource(), SQLDialect.POSTGRES);
    write(UNITS, UNIT_HEADER, UIO + ",,UIO,NO,true", FACULTY + "," + UIO + ",,NO,false");
    write(NAMES, NAME_HEADER, UIO + ",nb,Universitetet i Oslo", FACULTY + ",nb,Et fakultet");
    write(PARTS, "parent_identifier,child_identifier", UIO + "," + FACULTY);
    write(
        REPLACEMENTS,
        "identifier,replaced_by,replaced_at",
        "185.29.0.0," + UIO + "," + REPLACED_AT);
    StageUnits.run(sql, extract, DISCARDED);
  }

  @Test
  void shouldStageTheRowsOfTheFourFiles() {
    assertThat(stagedRows()).containsExactly(2, 2, 1, 1);
  }

  @Test
  void shouldStageAMissingValueAsNull() {
    assertThat(sql.fetchCount(StagedUnits.UNIT, StagedUnits.PARENT_IDENTIFIER.isNull()))
        .isEqualTo(1);
  }

  @Test
  void shouldStageTheCountryOfEveryUnit() {
    assertThat(sql.fetchCount(StagedUnits.UNIT, StagedUnits.COUNTRY.eq("NO"))).isEqualTo(2);
  }

  @Test
  void shouldRefuseAnExtractMadeBeforeItCarriedTheCountry() throws IOException {
    write(UNITS, "identifier,parent_identifier,acronym", UIO + ",,");

    assertThatThrownBy(() -> StageUnits.run(sql, extract, DISCARDED))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldAddTheCountryToAStagingTableMadeBeforeIt() {
    sql.dropSchema(STAGING).cascade().execute();
    sql.createSchema(STAGING).execute();
    sql.createTable(StagedUnits.UNIT)
        .columns(StagedUnits.IDENTIFIER, StagedUnits.PARENT_IDENTIFIER, StagedUnits.ACRONYM)
        .execute();

    StageUnits.run(sql, extract, DISCARDED);

    assertThat(sql.fetchCount(StagedUnits.UNIT, StagedUnits.COUNTRY.eq("NO"))).isEqualTo(2);
  }

  @Test
  void shouldStageWhetherEachUnitIsActive() {
    var staged =
        sql.select(StagedUnits.IDENTIFIER, StagedUnits.ACTIVE)
            .from(StagedUnits.UNIT)
            .fetchMap(StagedUnits.IDENTIFIER, StagedUnits.ACTIVE);

    assertThat(staged).isEqualTo(Map.of(UIO, "true", FACULTY, "false"));
  }

  @Test
  void shouldRefuseAnExtractMadeBeforeItCarriedTheActiveState() throws IOException {
    write(UNITS, "identifier,parent_identifier,acronym,country", UIO + ",,,NO");

    assertThatThrownBy(() -> StageUnits.run(sql, extract, DISCARDED))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldAddTheActiveStateToAStagingTableMadeBeforeIt() {
    sql.dropSchema(STAGING).cascade().execute();
    sql.createSchema(STAGING).execute();
    sql.createTable(StagedUnits.UNIT)
        .columns(
            StagedUnits.IDENTIFIER,
            StagedUnits.PARENT_IDENTIFIER,
            StagedUnits.ACRONYM,
            StagedUnits.COUNTRY)
        .execute();

    StageUnits.run(sql, extract, DISCARDED);

    assertThat(sql.fetchCount(StagedUnits.UNIT, StagedUnits.ACTIVE.isNotNull())).isEqualTo(2);
  }

  @Test
  void shouldLeaveOtherFilesInTheDirectoryAlone() throws IOException {
    write("unit_note.csv", "identifier,note", UIO + ",");

    StageUnits.run(sql, extract, DISCARDED);

    assertThat(stagedRows()).containsExactly(2, 2, 1, 1);
  }

  @Test
  void shouldStageTheTimeOfAReplacementAsItIsWritten() {
    var staged =
        sql.select(StagedUnits.REPLACED_AT)
            .from(StagedUnits.UNIT_REPLACEMENT)
            .fetchOne(StagedUnits.REPLACED_AT);

    assertThat(staged).isEqualTo(REPLACED_AT);
  }

  @Test
  void shouldRefuseAnExtractWithoutTheChangeLog() throws IOException {
    Files.delete(extract.resolve(REPLACEMENTS));

    assertThatThrownBy(() -> StageUnits.run(sql, extract, DISCARDED))
        .isInstanceOf(UncheckedIOException.class);
  }

  @Test
  void shouldReplaceWhatWasStagedBefore() throws IOException {
    write(UNITS, UNIT_HEADER, UIO + ",,,NO,true");

    StageUnits.run(sql, extract, DISCARDED);

    assertThat(stagedRows()).containsExactly(1, 2, 1, 1);
  }

  @Test
  void shouldRefuseARowTheStagingTableRefuses() throws IOException {
    write(NAMES, NAME_HEADER, UIO + ",nb,");

    assertThatThrownBy(() -> StageUnits.run(sql, extract, DISCARDED))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(StageUnits.ROWS_REFUSED + ": " + NAMES);
  }

  @Test
  void shouldPrintWhyNothingWasStaged() throws IOException {
    write(PARTS, "child_identifier,parent_identifier", FACULTY + "," + UIO);
    var output = new ByteArrayOutputStream();
    var report = new PrintStream(output, true, StandardCharsets.UTF_8);

    var refusal = catchThrowable(() -> StageUnits.run(sql, extract, report));

    assertThat(output.toString(StandardCharsets.UTF_8))
        .contains(StageUnits.NOT_STAGED + ": " + refusal.getMessage());
  }

  @Test
  void shouldPrintNoCountsWhenALaterFileIsRefused() throws IOException {
    write(PARTS, "child_identifier,parent_identifier", FACULTY + "," + UIO);
    var output = new ByteArrayOutputStream();
    var report = new PrintStream(output, true, StandardCharsets.UTF_8);

    var refusal = catchThrowable(() -> StageUnits.run(sql, extract, report));

    assertThat(output.toString(StandardCharsets.UTF_8))
        .as("after %s", refusal)
        .doesNotContain("rows from");
  }

  @Test
  void shouldPrintWhyNothingWasStagedWhenTheDatabaseFails() {
    var failing =
        DSL.using(
            new MockConnection(_ -> {
              throw new SQLException(DATABASE_DOWN);
            }),
            SQLDialect.POSTGRES);
    var output = new ByteArrayOutputStream();
    var report = new PrintStream(output, true, StandardCharsets.UTF_8);

    var failure = catchThrowable(() -> StageUnits.run(failing, extract, report));

    assertThat(output.toString(StandardCharsets.UTF_8))
        .contains(StageUnits.NOT_STAGED + ": " + failure.getMessage());
  }

  @Test
  void shouldKeepWhatWasStagedWhenALaterFileIsRefused() throws IOException {
    write(UNITS, UNIT_HEADER, UIO + ",,,NO,true");
    write(PARTS, "child_identifier,parent_identifier", FACULTY + "," + UIO);

    var refusal = catchThrowable(() -> StageUnits.run(sql, extract, DISCARDED));

    assertThat(stagedRows()).as("after %s", refusal).containsExactly(2, 2, 1, 1);
  }

  @Test
  void shouldStageInTheDatabaseTheEnvironmentNames() throws IOException {
    write(UNITS, UNIT_HEADER, UIO + ",,,NO,true");
    var arguments = database.connectionArguments();
    var environment =
        Map.of(
            StageUnits.DIRECTORY_VARIABLE, extract.toString(),
            LoadUnits.URL_VARIABLE, arguments[0],
            LoadUnits.USER_VARIABLE, arguments[1],
            LoadUnits.PASSWORD_VARIABLE, arguments[2]);

    StageUnits.connectAndRun(environment, DISCARDED);

    assertThat(stagedRows()).containsExactly(1, 2, 1, 1);
  }

  @Test
  void shouldRefuseArgumentsOnTheCommandLine() {
    var anArgument = new String[] {extract.toString()};

    assertThatThrownBy(() -> StageUnits.main(anArgument))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(LoadUnits.NO_ARGUMENTS);
  }

  private List<Integer> stagedRows() {
    return List.of(
        sql.fetchCount(StagedUnits.UNIT),
        sql.fetchCount(StagedUnits.UNIT_NAME),
        sql.fetchCount(StagedUnits.UNIT_PART),
        sql.fetchCount(StagedUnits.UNIT_REPLACEMENT));
  }

  private void write(String file, String... rows) throws IOException {
    Files.write(extract.resolve(file), List.of(rows));
  }
}
