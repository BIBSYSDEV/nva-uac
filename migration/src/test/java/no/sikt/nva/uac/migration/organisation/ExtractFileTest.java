package no.sikt.nva.uac.migration.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExtractFileTest {

  private static final String UIO = "185.90.0.0";
  private static final String NAME = "unit_name.csv";
  private static final String HEADER = "identifier,language,text";
  private static final ExtractFile NAMES =
      new ExtractFile(NAME, List.of("identifier", "language", "text"));

  @TempDir private Path directory;

  @Test
  void shouldReadTheRowsAfterTheHeader() throws IOException {
    write(HEADER, UIO + ",nb,Universitetet i Oslo", UIO + ",en,University of Oslo");

    assertThat(NAMES.rowsIn(directory))
        .containsExactly(
            new String[] {UIO, "nb", "Universitetet i Oslo"},
            new String[] {UIO, "en", "University of Oslo"});
  }

  @Test
  void shouldReadAnEmptyFieldAsMissing() throws IOException {
    write(HEADER, UIO + ",,");

    assertThat(NAMES.rowsIn(directory)).containsExactly(new String[] {UIO, null, null});
  }

  @Test
  void shouldReadAQuotedFieldAsItWasWritten() throws IOException {
    write(HEADER, UIO + ",nb,\" Senter for \"\"A\\B\"\", 'C'\nog Ærø \"");

    assertThat(NAMES.rowsIn(directory).getFirst()[2])
        .isEqualTo(" Senter for \"A\\B\", 'C'\nog Ærø ");
  }

  @Test
  void shouldRefuseAFirstRowThatIsNotTheColumns() throws IOException {
    write("IDENTIFIER,LANGUAGE,TEXT", UIO + ",nb,Universitetet i Oslo");

    assertThatThrownBy(() -> NAMES.rowsIn(directory))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(ExtractFile.UNEXPECTED_HEADER + ": " + NAME + " needs " + HEADER);
  }

  @Test
  void shouldRefuseAFileWithoutAnyRow() throws IOException {
    write();

    assertThatThrownBy(() -> NAMES.rowsIn(directory))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageStartingWith(ExtractFile.UNEXPECTED_HEADER);
  }

  @Test
  void shouldRefuseAFileWithOnlyTheHeader() throws IOException {
    write(HEADER);

    assertThatThrownBy(() -> NAMES.rowsIn(directory))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(ExtractFile.NO_ROWS + ": " + NAME);
  }

  @Test
  void shouldRefuseARowWithoutAFieldPerColumn() throws IOException {
    write(HEADER, UIO + ",nb,Universitetet i Oslo", UIO + ",en");

    assertThatThrownBy(() -> NAMES.rowsIn(directory))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(ExtractFile.UNEXPECTED_ROW + ": row 2 of " + NAME);
  }

  @Test
  void shouldFailWhenTheFileIsMissing() {
    assertThatThrownBy(() -> NAMES.rowsIn(directory))
        .isInstanceOf(UncheckedIOException.class)
        .hasMessageContaining(NAME);
  }

  @Test
  void shouldNameTheFileThatIsNotUtf8() throws IOException {
    Files.write(directory.resolve(NAME), new byte[] {(byte) 0xff, (byte) 0xfe, 'a'});

    assertThatThrownBy(() -> NAMES.rowsIn(directory))
        .isInstanceOf(UncheckedIOException.class)
        .hasMessageContaining(NAME);
  }

  private void write(String... rows) throws IOException {
    Files.write(directory.resolve(NAME), List.of(rows));
  }
}
