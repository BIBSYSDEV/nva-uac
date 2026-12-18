package no.sikt.nva.uac.organisation;

import java.util.Optional;
import no.sikt.nva.uac.shared.InvalidValueException;

/**
 * What a lookup of an identifier finds: a unit nva-uac holds, or a unit that is gone, of which only
 * the identifier and the successor are known. An identifier that is neither is not found at all.
 */
public sealed interface FoundUnit {

  /**
   * A unit nva-uac holds.
   *
   * @param unit the unit, never null
   * @param replacedBy the active unit its chain of changes leads to, never null, empty when the
   *     unit is active or has no successor
   */
  record Held(Unit unit, Optional<UnitIdentifier> replacedBy) implements FoundUnit {

    public static final String REQUIRED_FORM =
        "A unit that is held has a successor only when it is not active";

    /**
     * Validates the invariants.
     *
     * @throws InvalidValueException if a component is missing, or an active unit has a successor
     */
    public Held {
      if (unit == null || replacedBy == null || unit.active() && replacedBy.isPresent()) {
        throw new InvalidValueException(REQUIRED_FORM);
      }
    }
  }

  /**
   * A unit that is gone, which only the change log still names.
   *
   * @param identifier the identifier asked for, never null
   * @param replacedBy the active unit its chain of changes leads to, never null
   */
  record Gone(UnitIdentifier identifier, UnitIdentifier replacedBy) implements FoundUnit {

    public static final String REQUIRED_FORM =
        "A unit that is gone has an identifier and a successor";

    /**
     * Validates the invariants.
     *
     * @throws InvalidValueException if a component is missing
     */
    public Gone {
      if (identifier == null || replacedBy == null) {
        throw new InvalidValueException(REQUIRED_FORM);
      }
    }
  }
}
