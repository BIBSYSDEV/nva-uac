package no.sikt.nva.uac.migration.organisation;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Table;
import org.jooq.impl.DSL;

/**
 * Fills the staging tables from the extract: one {@link ExtractFile} per table, named after it
 * ({@code unit.csv}, {@code unit_name.csv}, {@code unit_part.csv}, {@code unit_replacement.csv}),
 * with the table's columns. What staging held is replaced in one transaction, so staging is either
 * the files or what it was. Other files in the directory are left alone, so one extract can hold
 * the files of later steps too. Invoked by the Gradle task {@code stageUnits}, which passes the
 * environment on.
 */
public final class StageUnits {

  public static final String DIRECTORY_VARIABLE = "MIGRATION_EXTRACT";
  public static final String ROWS_REFUSED = "The staging table refused the rows";
  public static final String NOT_STAGED = "Not staged";

  private static final int ROWS_PER_BATCH = 1000;
  private static final List<Staged> TABLES =
      List.of(
          new Staged(
              StagedUnits.UNIT,
              List.of(
                  StagedUnits.IDENTIFIER,
                  StagedUnits.PARENT_IDENTIFIER,
                  StagedUnits.ACRONYM,
                  StagedUnits.COUNTRY,
                  StagedUnits.ACTIVE)),
          new Staged(
              StagedUnits.UNIT_NAME,
              List.of(StagedUnits.IDENTIFIER, StagedUnits.LANGUAGE, StagedUnits.TEXT)),
          new Staged(
              StagedUnits.UNIT_PART, List.of(StagedUnits.LISTED_PARENT, StagedUnits.LISTED_CHILD)),
          new Staged(
              StagedUnits.UNIT_REPLACEMENT,
              List.of(StagedUnits.IDENTIFIER, StagedUnits.REPLACED_BY, StagedUnits.REPLACED_AT)));

  private StageUnits() {
    // NO-OP
  }

  /** Runs the step as the process environment says; arguments are refused, as in the load. */
  public static void main(String[] arguments) {
    if (arguments.length > 0) {
      throw new IllegalArgumentException(LoadUnits.NO_ARGUMENTS);
    }
    connectAndRun(System.getenv(), System.out);
  }

  /**
   * Connects as the environment says and stages the files in the directory it names.
   *
   * @param environment holds {@link #DIRECTORY_VARIABLE} and the connection variables of the load
   * @return the number of rows staged
   */
  public static int connectAndRun(Map<String, String> environment, PrintStream out) {
    var directory = Path.of(LoadUnits.required(environment, DIRECTORY_VARIABLE));
    return LoadUnits.connected(environment, sql -> run(sql, directory, out));
  }

  /**
   * Replaces what is staged with the rows of the four files, and prints the count of each, or why
   * nothing was staged.
   *
   * @return the number of rows staged
   * @throws IllegalArgumentException if a file is not an {@link ExtractFile} of its table, or the
   *     table refuses a row
   * @throws UncheckedIOException if a file is missing or cannot be read
   * @throws org.jooq.exception.DataAccessException if the database fails
   */
  public static int run(DSLContext sql, Path directory, PrintStream out) {
    out.println("# Staged: units");
    out.println();
    try {
      StagedUnits.createIn(sql);
      // The counts are printed after the commit, so the report never counts rows that were undone
      var replaced =
          sql.transactionResult(transaction ->
              TABLES.stream()
                  .map(table -> table.replaceFrom(directory, DSL.using(transaction)))
                  .toList());
      replaced.forEach(
          file -> out.println("- %d rows from %s".formatted(file.rows(), file.name())));
      out.println();
      return replaced.stream().mapToInt(Replaced::rows).sum();
    } catch (RuntimeException refusal) {
      out.println("%s: %s".formatted(NOT_STAGED, refusal.getMessage()));
      throw refusal;
    }
  }

  private record Replaced(String name, int rows) {}

  private record Staged(Table<?> table, List<Field<String>> columns) {

    private Replaced replaceFrom(Path directory, DSLContext sql) {
      var file =
          new ExtractFile(table.getName() + ".csv", columns.stream().map(Field::getName).toList());
      var rows = file.rowsIn(directory);
      sql.deleteFrom(table).execute();
      try {
        var loaded =
            sql.loadInto(table)
                .batchAfter(ROWS_PER_BATCH)
                .loadArrays(rows.stream())
                .fields(columns)
                .execute();
        if (!loaded.errors().isEmpty()) {
          throw new IllegalArgumentException(
              "%s: %s".formatted(ROWS_REFUSED, file.name()),
              loaded.errors().getFirst().exception());
        }
      } catch (IOException exception) {
        throw new UncheckedIOException(exception);
      }
      return new Replaced(file.name(), rows.size());
    }
  }
}
