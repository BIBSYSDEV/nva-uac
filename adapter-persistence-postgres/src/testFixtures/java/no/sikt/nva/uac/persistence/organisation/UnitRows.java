package no.sikt.nva.uac.persistence.organisation;

import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_LABEL;

import org.jooq.DSLContext;

/**
 * Writes well-formed rows, in Norway, for the repository tests; writing is not yet a use case. A
 * unit is active unless it is written as inactive.
 */
public final class UnitRows {

  private static final String NORWAY = "NO";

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

  public void deleteAll() {
    sql.deleteFrom(UNIT).execute();
  }

  private void unitIn(String identifier, String parent, boolean active) {
    sql.insertInto(UNIT, UNIT.IDENTIFIER, UNIT.PARENT_IDENTIFIER, UNIT.COUNTRY, UNIT.ACTIVE)
        .values(identifier, parent, NORWAY, active)
        .execute();
  }
}
