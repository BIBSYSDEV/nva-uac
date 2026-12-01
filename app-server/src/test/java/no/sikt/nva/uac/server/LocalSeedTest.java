package no.sikt.nva.uac.server;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import no.sikt.nva.uac.persistence.MigratedDatabase;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Test;

/** The units dev mode adds must fit the schema, and adding them again must change nothing. */
class LocalSeedTest {

  private static final Path SEED = Path.of("dev/seed/R__local_units.sql");
  private static final int UNITS_IN_THE_SEED = 3;

  @Test
  void shouldLoadTheLocalUnitsAgainWithoutAddingAny() throws IOException {
    var seed = Files.readString(SEED);
    try (var database = MigratedDatabase.start()) {
      var sql = DSL.using(database.dataSource(), SQLDialect.POSTGRES);
      run(sql, seed);
      run(sql, seed);

      assertThat(sql.fetchCount(DSL.table("unit"))).isEqualTo(UNITS_IN_THE_SEED);
    }
  }

  private static void run(DSLContext sql, String script) {
    sql.connection(connection -> {
      try (var statement = connection.createStatement()) {
        statement.execute(script);
      }
    });
  }
}
