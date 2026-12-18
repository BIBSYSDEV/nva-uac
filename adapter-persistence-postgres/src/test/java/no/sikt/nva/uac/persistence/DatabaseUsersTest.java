package no.sikt.nva.uac.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The users {@code infrastructure/database-users.sql} makes. It runs twice as an owner without
 * superuser rights, as Aurora's master user is, on a database that owner migrated and staged
 * before, as in sandbox and dev. Each test runs in a transaction that is rolled back.
 */
class DatabaseUsersTest {

  private static final Path SCRIPT = Path.of("..", "infrastructure", "database-users.sql");
  private static final String INSUFFICIENT_PRIVILEGE = "42501";
  private static final String OWNER = "nvauac_admin";
  private static final String OWNER_PASSWORD = "only-in-this-test";
  private static final String AS_OWNER = "SET LOCAL ROLE " + OWNER;
  private static final String AS_APPLICATION = "SET LOCAL ROLE uac_app";
  private static final String AS_MIGRATOR = "SET LOCAL ROLE uac_migrator";

  private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:17-alpine");

  @BeforeAll
  static void makeTheUsersInAMigratedDatabase() throws IOException, SQLException {
    DATABASE.start();
    runAs(
        DATABASE.getUsername(),
        DATABASE.getPassword(),
        "CREATE ROLE %s LOGIN CREATEROLE CREATEDB PASSWORD '%s'".formatted(OWNER, OWNER_PASSWORD),
        "ALTER DATABASE %s OWNER TO %s".formatted(DATABASE.getDatabaseName(), OWNER),
        // Only RDS and Aurora have the role; there the master user may grant it
        "CREATE ROLE rds_iam",
        "GRANT rds_iam TO %s WITH ADMIN OPTION".formatted(OWNER));
    Flyway.configure().dataSource(DATABASE.getJdbcUrl(), OWNER, OWNER_PASSWORD).load().migrate();
    var script = Files.readString(SCRIPT);
    runAs(OWNER, OWNER_PASSWORD, "CREATE SCHEMA staging", "CREATE TABLE staging.unit (id text)");
    runAs(OWNER, OWNER_PASSWORD, script);
    runAs(OWNER, OWNER_PASSWORD, script);
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.stop();
  }

  @Test
  void shouldLetTheApplicationReadAndWriteRows() {
    assertThatCode(() ->
            inTransaction(
                AS_APPLICATION,
                "INSERT INTO unit (identifier) VALUES ('185.90.0.0')",
                "INSERT INTO unit_label VALUES ('185.90.0.0', 'nb', 'Universitetet i Oslo')",
                "UPDATE unit SET acronym = 'UiO'",
                "SELECT count(*) FROM unit_label",
                "DELETE FROM unit"))
        .doesNotThrowAnyException();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "CREATE TABLE elsewhere (id text)",
        "ALTER TABLE unit ADD COLUMN extra text",
        "TRUNCATE unit",
        "CREATE SCHEMA elsewhere",
        "SELECT count(*) FROM staging.unit",
        "DELETE FROM flyway_schema_history",
        "CREATE ROLE someone"
      })
  void shouldRefuseTheApplicationAnythingButRowsInPublic(String statement) {
    var refusal = catchThrowable(() -> inTransaction(AS_APPLICATION, statement));

    assertThat(sqlStateOf(refusal)).isEqualTo(INSUFFICIENT_PRIVILEGE);
  }

  @Test
  void shouldMakeBothUsersLogInWithIamWhereRdsIamExists() {
    assertThatCode(() ->
            inTransaction(
                "DO $$ BEGIN ASSERT pg_has_role('uac_app', 'rds_iam', 'MEMBER')"
                    + " AND pg_has_role('uac_migrator', 'rds_iam', 'MEMBER'); END $$"))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldLetTheMigratorChangeTheSchemasAndEmptyTheTables() {
    assertThatCode(() ->
            inTransaction(
                AS_MIGRATOR,
                "ALTER TABLE unit ADD COLUMN extra text",
                "TRUNCATE unit CASCADE",
                "TRUNCATE staging.unit",
                "CREATE SCHEMA branch_example",
                "CREATE TABLE branch_example.unit (id text)"))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldLetTheApplicationUseTablesTheMigratorMakesLater() {
    assertThatCode(() ->
            inTransaction(
                AS_MIGRATOR,
                "CREATE TABLE later (id text)",
                AS_APPLICATION,
                "INSERT INTO later VALUES ('row')"))
        .doesNotThrowAnyException();
  }

  // Until the deployment switches users, the function and the migrations still log in as the owner
  @Test
  void shouldLetTheOwnerKeepMigratingAndWriting() {
    assertThatCode(() ->
            inTransaction(
                AS_OWNER,
                "ALTER TABLE unit ADD COLUMN extra text",
                "INSERT INTO unit (identifier) VALUES ('185.90.0.0')"))
        .doesNotThrowAnyException();
  }

  private static void inTransaction(String... statements) throws SQLException {
    try (var connection =
            DriverManager.getConnection(
                DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword());
        var statement = connection.createStatement()) {
      connection.setAutoCommit(false);
      try {
        for (var sql : statements) {
          statement.execute(sql);
        }
      } finally {
        connection.rollback();
      }
    }
  }

  private static void runAs(String user, String password, String... statements)
      throws SQLException {
    try (var connection = DriverManager.getConnection(DATABASE.getJdbcUrl(), user, password);
        var statement = connection.createStatement()) {
      for (var sql : statements) {
        statement.execute(sql);
      }
    }
  }

  private static String sqlStateOf(Throwable refusal) {
    return refusal instanceof SQLException failure
        ? failure.getSQLState()
        : String.valueOf(refusal);
  }
}
