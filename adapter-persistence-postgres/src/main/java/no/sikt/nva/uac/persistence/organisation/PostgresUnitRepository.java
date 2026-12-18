package no.sikt.nva.uac.persistence.organisation;

import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_LABEL;
import static no.sikt.nva.uac.persistence.jooq.Tables.UNIT_REPLACEMENT;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.multiset;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.val;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import no.sikt.nva.uac.organisation.ChangeLog;
import no.sikt.nva.uac.organisation.Replacement;
import no.sikt.nva.uac.organisation.Unit;
import no.sikt.nva.uac.organisation.UnitIdentifier;
import no.sikt.nva.uac.organisation.UnitRepository;
import no.sikt.nva.uac.shared.CountryCode;
import no.sikt.nva.uac.shared.Labels;
import no.sikt.nva.uac.shared.LanguageTag;
import no.sikt.nva.uac.shared.LanguageTaggedText;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Name;
import org.jooq.Record2;
import org.jooq.Record6;
import org.jooq.Result;

/**
 * {@link UnitRepository} over the {@code unit}, {@code unit_label} and {@code unit_replacement}
 * tables. A unit is one query, the row with its labels as a nested result. The change log reachable
 * from an identifier is another: a recursive query whose {@code UNION} drops an identifier it has
 * reached before, so a ring ends the walk.
 */
public final class PostgresUnitRepository implements UnitRepository {

  private static final Name REACHED = name("reached");
  private static final Field<String> REACHED_IDENTIFIER =
      field(name("reached", "identifier"), String.class);

  private final DSLContext sql;

  public PostgresUnitRepository(DSLContext sql) {
    this.sql = Objects.requireNonNull(sql, "A jOOQ context is required");
  }

  @Override
  public Optional<Unit> find(UnitIdentifier identifier) {
    return sql.select(
            UNIT.IDENTIFIER,
            UNIT.ACRONYM,
            UNIT.PARENT_IDENTIFIER,
            UNIT.COUNTRY,
            UNIT.ACTIVE,
            multiset(
                select(UNIT_LABEL.LANGUAGE, UNIT_LABEL.TEXT)
                    .from(UNIT_LABEL)
                    .where(UNIT_LABEL.UNIT_IDENTIFIER.eq(UNIT.IDENTIFIER))))
        .from(UNIT)
        .where(UNIT.IDENTIFIER.eq(identifier.toString()))
        .fetchOptional(PostgresUnitRepository::toUnit);
  }

  @Override
  public ChangeLog changeLogFrom(UnitIdentifier identifier) {
    var reached =
        REACHED
            .fields(REACHED_IDENTIFIER.getName())
            .as(
                select(val(identifier.toString()).cast(UNIT_REPLACEMENT.IDENTIFIER.getDataType()))
                    .union(
                        select(UNIT_REPLACEMENT.REPLACED_BY)
                            .from(UNIT_REPLACEMENT)
                            .join(table(REACHED))
                            .on(UNIT_REPLACEMENT.IDENTIFIER.eq(REACHED_IDENTIFIER))));
    var rows =
        sql.withRecursive(reached)
            .select(
                UNIT_REPLACEMENT.IDENTIFIER,
                UNIT_REPLACEMENT.REPLACED_BY,
                UNIT_REPLACEMENT.REPLACED_AT,
                UNIT.ACTIVE)
            .from(UNIT_REPLACEMENT)
            .join(reached)
            .on(UNIT_REPLACEMENT.IDENTIFIER.eq(REACHED_IDENTIFIER))
            .leftJoin(UNIT)
            .on(UNIT.IDENTIFIER.eq(UNIT_REPLACEMENT.REPLACED_BY))
            .fetch();
    var replacements =
        rows.map(row ->
            new Replacement(
                UnitIdentifier.parse(row.value1()),
                UnitIdentifier.parse(row.value2()),
                row.value3()));
    // A target that is no unit has no active state; one reached by two rows is counted once
    var activeByUnit =
        rows.stream()
            .filter(row -> row.value4() != null)
            .map(row -> Map.entry(UnitIdentifier.parse(row.value2()), row.value4()))
            .distinct()
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    return new ChangeLog(replacements, activeByUnit);
  }

  private static Unit toUnit(
      Record6<String, String, String, String, Boolean, Result<Record2<String, String>>> row) {
    return new Unit(
        UnitIdentifier.parse(row.value1()),
        toLabels(row.value6()),
        Optional.ofNullable(row.value2()),
        Optional.ofNullable(row.value3()).map(UnitIdentifier::parse),
        new CountryCode(row.value4()),
        row.value5());
  }

  private static Labels toLabels(Result<Record2<String, String>> labels) {
    return Labels.from(
        labels.map(
            label -> new LanguageTaggedText(new LanguageTag(label.value1()), label.value2())));
  }
}
