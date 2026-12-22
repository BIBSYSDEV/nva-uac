package no.sikt.nva.uac.migration.organisation;

import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_LABEL;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_REPLACEMENT;
import static org.jooq.impl.DSL.row;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import no.sikt.nva.uac.organisation.Replacement;
import no.sikt.nva.uac.organisation.Unit;
import no.sikt.nva.uac.organisation.UnitIdentifier;
import no.sikt.nva.uac.shared.CountryCode;
import no.sikt.nva.uac.shared.Labels;
import no.sikt.nva.uac.shared.LanguageTag;
import no.sikt.nva.uac.shared.LanguageTaggedText;
import org.jooq.Configuration;
import org.jooq.DSLContext;
import org.jooq.Record5;
import org.jooq.impl.DSL;

/**
 * Replaces the units and names in the real tables with those staged, in one transaction, so a
 * failed load leaves what the tables held, and a load with nothing staged is refused before
 * anything is removed. Every staged row becomes a {@link Unit} first, so the domain's invariants
 * decide what is loaded; the database constraints then agree by construction. The rows are deleted
 * rather than truncated, so readers keep seeing the old units until the commit instead of waiting
 * for a lock.
 *
 * <p>The load makes the tables equal to what is staged, on purpose, so a shorter extract removes
 * units. The change log is replaced in the same transaction; each staged row becomes a {@link
 * Replacement} first, with its time read in the form {@code 2016-01-18T10:31:07}. Once a table with
 * data of its own refers to a unit (employments, Phase 2), deleting a unit it refers to fails the
 * load, and the load must then keep the units that stay.
 *
 * <p>Parents are inserted before their children, in the order the {@code partOf} relation gives and
 * not in any order read from the identifiers (ADR 0003); a parent that is not staged, or a cycle of
 * parents, fails the load before anything is written, and the message names the identifier at which
 * the walk up the parents failed. Identifiers are safe to name because they have passed the form
 * check by then.
 */
public final class UnitLoader {

  public static final String NOTHING_STAGED =
      "Nothing is staged; the load would empty the unit tables";
  public static final String PARENT_NOT_STAGED = "A staged unit names a parent that is not staged";
  public static final String PARENTS_FORM_A_CYCLE = "The staged parents form a cycle";
  public static final String UNIT_WITHOUT_NAME = "A staged unit has no name in any language";
  public static final String UNIT_WITHOUT_COUNTRY = "A staged unit has no country";
  public static final String UNIT_WITHOUT_ACTIVE_STATE =
      "A staged unit is not marked true or false for active";
  public static final String REPLACEMENT_WITHOUT_TIME =
      "A staged replacement has no time of the form 2016-01-18T10:31:07";

  /** The staged values the load takes for whether a unit is active, and what each means. */
  static final Map<String, Boolean> ACTIVE_STATES = Map.of("true", true, "false", false);

  private final DSLContext sql;

  public UnitLoader(DSLContext sql) {
    this.sql = Objects.requireNonNull(sql, "A jOOQ context is required");
  }

  /**
   * Replaces what the real tables hold with everything staged.
   *
   * @return the number of units loaded
   * @throws IllegalStateException if nothing is staged, a staged unit has no name, no country or no
   *     active state, a staged parent is not staged itself, the staged parents form a cycle, or a
   *     staged replacement has no time in the required form
   * @throws no.sikt.nva.uac.shared.InvalidIdentifierException if a staged identifier is malformed
   * @throws no.sikt.nva.uac.shared.InvalidValueException if a staged unit, name or replacement
   *     breaks an invariant
   */
  public int load() {
    return sql.transactionResult(this::loadWithin);
  }

  private int loadWithin(Configuration transaction) {
    var inTransaction = DSL.using(transaction);
    var units = stagedUnits(inTransaction);
    // Empty staging would empty the tables, and the reconciliation after it would call that clean
    if (units.isEmpty()) {
      throw new IllegalStateException(NOTHING_STAGED);
    }
    var replacements = stagedReplacements(inTransaction);
    // The names go with their units (ON DELETE CASCADE); the change log refers to no unit
    inTransaction.deleteFrom(UNIT).execute();
    inTransaction.deleteFrom(UNIT_REPLACEMENT).execute();
    units.forEach(unit -> insert(inTransaction, unit));
    insert(inTransaction, replacements);
    return units.size();
  }

  private static List<Unit> stagedUnits(DSLContext sql) {
    var names = stagedNames(sql);
    var staged =
        sql
            .select(
                StagedUnits.IDENTIFIER,
                StagedUnits.PARENT_IDENTIFIER,
                StagedUnits.ACRONYM,
                StagedUnits.COUNTRY,
                StagedUnits.ACTIVE)
            .from(StagedUnits.UNIT)
            .fetch(row -> toUnit(row, names))
            .stream()
            .collect(Collectors.toMap(Unit::identifier, Function.identity()));
    return staged.values().stream()
        .map(unit -> new Placed(depth(unit, staged), unit))
        .sorted(Comparator.comparingInt(Placed::depth))
        .map(Placed::unit)
        .toList();
  }

  private record Placed(int depth, Unit unit) {}

  private static Map<String, Labels> stagedNames(DSLContext sql) {
    return sql
        .select(StagedUnits.IDENTIFIER, StagedUnits.LANGUAGE, StagedUnits.TEXT)
        .from(StagedUnits.UNIT_NAME)
        .fetchGroups(
            StagedUnits.IDENTIFIER,
            row -> new LanguageTaggedText(new LanguageTag(row.value2()), row.value3()))
        .entrySet()
        .stream()
        .collect(Collectors.toMap(Map.Entry::getKey, entry -> Labels.from(entry.getValue())));
  }

  private static Unit toUnit(
      Record5<String, String, String, String, String> row, Map<String, Labels> names) {
    var identifier = UnitIdentifier.parse(row.value1());
    return new Unit(
        identifier,
        Optional.ofNullable(names.get(row.value1()))
            .orElseThrow(() -> failure(UNIT_WITHOUT_NAME, identifier)),
        Optional.ofNullable(row.value3()),
        Optional.ofNullable(row.value2()).map(UnitIdentifier::parse),
        stagedCountry(row.value4(), identifier),
        stagedActiveState(row.value5(), identifier));
  }

  private static CountryCode stagedCountry(String code, UnitIdentifier identifier) {
    return Optional.ofNullable(code)
        .map(CountryCode::new)
        .orElseThrow(() -> failure(UNIT_WITHOUT_COUNTRY, identifier));
  }

  private static List<Replacement> stagedReplacements(DSLContext sql) {
    return sql.select(StagedUnits.IDENTIFIER, StagedUnits.REPLACED_BY, StagedUnits.REPLACED_AT)
        .from(StagedUnits.UNIT_REPLACEMENT)
        .fetch(row -> {
          var identifier = UnitIdentifier.parse(row.value1());
          return new Replacement(
              identifier,
              UnitIdentifier.parse(row.value2()),
              timeIn(row.value3())
                  .orElseThrow(() -> failure(REPLACEMENT_WITHOUT_TIME, identifier)));
        });
  }

  /** The time a staged replacement holds, or empty when it holds none of the required form. */
  static Optional<LocalDateTime> timeIn(String staged) {
    try {
      return Optional.ofNullable(staged).map(LocalDateTime::parse);
    } catch (DateTimeParseException unreadable) {
      return Optional.empty();
    }
  }

  private static boolean stagedActiveState(String state, UnitIdentifier identifier) {
    return Optional.ofNullable(state)
        .map(ACTIVE_STATES::get)
        .orElseThrow(() -> failure(UNIT_WITHOUT_ACTIVE_STATE, identifier));
  }

  private static int depth(Unit unit, Map<UnitIdentifier, Unit> staged) {
    var ancestors = new HashSet<UnitIdentifier>();
    var current = unit;
    while (current.partOf().isPresent()) {
      var parent = current.partOf().orElseThrow();
      if (!ancestors.add(parent)) {
        throw failure(PARENTS_FORM_A_CYCLE, parent);
      }
      current = stagedParent(parent, staged);
    }
    return ancestors.size();
  }

  private static Unit stagedParent(UnitIdentifier parent, Map<UnitIdentifier, Unit> staged) {
    return Optional.ofNullable(staged.get(parent))
        .orElseThrow(() -> failure(PARENT_NOT_STAGED, parent));
  }

  private static IllegalStateException failure(String reason, UnitIdentifier identifier) {
    return new IllegalStateException("%s: %s".formatted(reason, identifier));
  }

  private static void insert(DSLContext sql, List<Replacement> replacements) {
    if (!replacements.isEmpty()) {
      sql.insertInto(
              UNIT_REPLACEMENT,
              UNIT_REPLACEMENT.IDENTIFIER,
              UNIT_REPLACEMENT.REPLACED_BY,
              UNIT_REPLACEMENT.REPLACED_AT)
          .valuesOfRows(
              replacements.stream()
                  .map(replacement ->
                      row(
                          replacement.identifier().toString(),
                          replacement.replacedBy().toString(),
                          replacement.replacedAt()))
                  .toList())
          .execute();
    }
  }

  private static void insert(DSLContext sql, Unit unit) {
    sql.insertInto(
            UNIT, UNIT.IDENTIFIER, UNIT.ACRONYM, UNIT.PARENT_IDENTIFIER, UNIT.COUNTRY, UNIT.ACTIVE)
        .values(
            unit.identifier().toString(),
            unit.acronym().orElse(null),
            unit.partOf().map(UnitIdentifier::toString).orElse(null),
            unit.country().value(),
            unit.active())
        .execute();
    unit.name()
        .byLanguage()
        .forEach((language, text) ->
            sql.insertInto(
                    UNIT_LABEL, UNIT_LABEL.UNIT_IDENTIFIER, UNIT_LABEL.LANGUAGE, UNIT_LABEL.TEXT)
                .values(unit.identifier().toString(), language.value(), text)
                .execute());
  }
}
