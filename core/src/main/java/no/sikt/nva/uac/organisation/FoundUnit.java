package no.sikt.nva.uac.organisation;

import java.util.Optional;
import no.sikt.nva.uac.shared.InvalidValueException;

/**
 * What a lookup of an identifier finds: a unit nva-uac holds, with the successor its chain of
 * changes leads to when it is not active and one is found, or a unit that is gone from Cristin, of
 * which only the identifier and the successor are known. An identifier that is neither is not found
 * at all.
 *
 * @param identifier the identifier asked for, never null
 * @param unit the unit, never null, empty when it is gone
 * @param replacedBy the successor, never null; empty when the unit is active or has none, and
 *     present when the unit is gone
 */
public record FoundUnit(
    UnitIdentifier identifier, Optional<Unit> unit, Optional<UnitIdentifier> replacedBy) {

  public static final String REQUIRED_FORM =
      "A unit found is the unit asked for, with a successor only when it is not active, or a unit"
          + " that is gone, with its successor";

  /**
   * Validates the invariants.
   *
   * @throws InvalidValueException if a component is missing, the unit is not the one asked for, an
   *     active unit has a successor, or a unit that is gone has none
   */
  public FoundUnit {
    if (identifier == null
        || unit == null
        || replacedBy == null
        || unit.filter(held -> !held.identifier().equals(identifier)).isPresent()
        || (unit.filter(Unit::active).isPresent() && replacedBy.isPresent())
        || (unit.isEmpty() && replacedBy.isEmpty())) {
      throw new InvalidValueException(REQUIRED_FORM);
    }
  }

  /** A unit nva-uac holds, with its successor when it is not active and one is found. */
  public static FoundUnit held(Unit unit, Optional<UnitIdentifier> replacedBy) {
    return new FoundUnit(unit.identifier(), Optional.of(unit), replacedBy);
  }

  /** A unit that is gone from Cristin, and the active unit its chain of changes leads to. */
  public static FoundUnit gone(UnitIdentifier identifier, UnitIdentifier replacedBy) {
    return new FoundUnit(identifier, Optional.empty(), Optional.of(replacedBy));
  }
}
