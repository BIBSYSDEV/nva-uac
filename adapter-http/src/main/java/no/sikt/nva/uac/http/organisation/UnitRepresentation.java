package no.sikt.nva.uac.http.organisation;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;
import no.sikt.nva.uac.organisation.Unit;
import no.sikt.nva.uac.organisation.UnitIdentifier;
import no.sikt.nva.uac.shared.LanguageTag;

/**
 * The JSON representation of a unit.
 *
 * @param id the dotted identifier
 * @param name the name by language tag, in tag order
 * @param acronym the acronym, absent when the unit has none
 * @param partOf the dotted identifier of the parent, absent for a root
 * @param country the code of the country the unit is in
 * @param active whether the unit is active; one that is not keeps its name and its parent
 * @param replacedBy the dotted identifier of the active unit its chain of changes ends in, absent
 *     for an active unit and for one whose chain ends in no active unit
 */
public record UnitRepresentation(
    String id,
    SortedMap<String, String> name,
    Optional<String> acronym,
    Optional<String> partOf,
    String country,
    boolean active,
    Optional<String> replacedBy)
    implements FoundUnitRepresentation {

  /** Projects a unit and its successor onto their representation. */
  public static UnitRepresentation from(Unit unit, Optional<UnitIdentifier> replacedBy) {
    return new UnitRepresentation(
        unit.identifier().toString(),
        nameByLanguageTag(unit.name().byLanguage()),
        unit.acronym(),
        unit.partOf().map(Object::toString),
        unit.country().value(),
        unit.active(),
        replacedBy.map(Object::toString));
  }

  private static SortedMap<String, String> nameByLanguageTag(Map<LanguageTag, String> name) {
    var byTag =
        name.entrySet().stream()
            .collect(Collectors.toMap(entry -> entry.getKey().value(), Map.Entry::getValue));
    return Collections.unmodifiableSortedMap(new TreeMap<>(byTag));
  }
}
