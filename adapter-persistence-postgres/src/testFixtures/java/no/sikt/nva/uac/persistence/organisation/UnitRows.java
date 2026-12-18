package no.sikt.nva.uac.persistence.organisation;

import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_LABEL;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_REPLACEMENT;

import java.time.LocalDateTime;
import org.jooq.DSLContext;

/**
 * Writes well-formed rows, in Norway, for the repository tests; writing is not yet a use case. A
 * unit is active unless it is written as inactive.
 */
public final class UnitRows {

  private static final String NORWAY = "NO";
  private static final LocalDateTime REPLACED_AT = LocalDateTime.of(2016, 1, 18, 10, 31, 7);

  private final DSLContext sql;

  public UnitRows(DSLContext sql) {
    this.sql = sql;
  }

  public void institution(String identifier, String acronym) {
    sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.ACRONYM, UNIT.COUNTRY, UNIT.ACTIVE)
        .values(identifier, acronym, NORWAY, true)
        .execute();
  }

  public void unit(String identifier, String parent) {
    unitIn(identifier, parent, true);
  }

  public void inactiveUnit(String identifier, String parent) {
    unitIn(identifier, parent, false);
  }

  public void label(String unit, String language, String text) {
    sql.insertInto(UNIT_LABEL, UNIT_LABEL.UNIT_IDENTIFIER, UNIT_LABEL.LANGUAGE, UNIT_LABEL.TEXT)
        .values(unit, language, text)
        .execute();
  }

  public void replacement(String identifier, String replacedBy) {
    sql.insertInto(
            UNIT_REPLACEMENT,
            UNIT_REPLACEMENT.IDENTIFIER,
            UNIT_REPLACEMENT.REPLACED_BY,
            UNIT_REPLACEMENT.REPLACED_AT)
        .values(identifier, replacedBy, REPLACED_AT)
        .execute();
  }

  public void deleteAll() {
    sql.deleteFrom(UNIT).execute();
    sql.deleteFrom(UNIT_REPLACEMENT).execute();
  }

  private void unitIn(String identifier, String parent, boolean active) {
    sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.PARENT_IDENTIFIER, UNIT.COUNTRY, UNIT.ACTIVE)
        .values(identifier, parent, NORWAY, active)
        .execute();
  }
}
