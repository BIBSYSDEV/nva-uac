package no.sikt.nva.uac.migration.organisation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.jooq.tools.csv.CSVParser;
import org.jooq.tools.csv.CSVReader;

/**
 * One CSV file of the extract, in the form the staging takes: UTF-8, comma-separated, a header row
 * naming the columns in order, then at least one row with a field per column. A field is in double
 * quotes when it holds a comma, a quote or a line break; a quote inside it is doubled, and nothing
 * else is an escape. An empty field is a missing value. Values are read as written, except that a
 * line break inside a field becomes a line feed.
 *
 * @param name the name of the file
 * @param columns the names the header row must hold, in order
 */
public record ExtractFile(String name, List<String> columns) {

  public static final String UNEXPECTED_HEADER = "The first row must name the columns in order";
  public static final String UNEXPECTED_ROW = "A row must have one field per column";
  public static final String NO_ROWS = "A file must have rows after the header";

  public ExtractFile {
    columns = List.copyOf(columns);
  }

  /**
   * Reads the rows after the header from the file of this name in the directory.
   *
   * @return the rows in the order of the file, each with null where the field is empty
   * @throws IllegalArgumentException if the file is not in the form above
   * @throws UncheckedIOException if the file is missing or cannot be read
   */
  public List<String[]> rowsIn(Path directory) {
    var all = read(directory.resolve(name));
    if (!all.stream().findFirst().map(List::of).equals(Optional.of(columns))) {
      throw new IllegalArgumentException(
          "%s: %s needs %s".formatted(UNEXPECTED_HEADER, name, String.join(",", columns)));
    }
    var rows = all.subList(1, all.size());
    if (rows.isEmpty()) {
      throw new IllegalArgumentException("%s: %s".formatted(NO_ROWS, name));
    }
    IntStream.range(0, rows.size())
        .filter(row -> rows.get(row).length != columns.size())
        .findFirst()
        .ifPresent(this::refuseRow);
    return rows.stream().map(ExtractFile::withMissingValues).toList();
  }

  private static List<String[]> read(Path file) {
    try (var reader = Files.newBufferedReader(file);
        var csv = new CSVReader(reader, ',', '"', CSVParser.NULL_CHARACTER, 0, false, false)) {
      return csv.readAll();
    } catch (IOException exception) {
      throw new UncheckedIOException(file.toString(), exception);
    }
  }

  private void refuseRow(int index) {
    throw new IllegalArgumentException(
        "%s: row %d of %s".formatted(UNEXPECTED_ROW, index + 1, name));
  }

  private static String[] withMissingValues(String... row) {
    return Arrays.stream(row).map(value -> value.isEmpty() ? null : value).toArray(String[]::new);
  }
}
