package no.sikt.nva.uac.organisation;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.stream.Stream;
import no.sikt.nva.uac.shared.InvalidValueException;

/**
 * A row of Cristin's change log: a unit was replaced by another, at a time in Cristin's local time
 * without a zone. Neither identifier need be a unit nva-uac holds: the first may be gone, and the
 * second may never have been one.
 *
 * @param identifier the identifier of the unit that was replaced, never null
 * @param replacedBy the identifier of the unit that took over, never null and never the first
 * @param replacedAt when the change was made, never null
 */
public record Replacement(
    UnitIdentifier identifier, UnitIdentifier replacedBy, LocalDateTime replacedAt) {

  public static final String REQUIRED_FORM =
      "A replacement has an identifier, another identifier that replaced it, and a time";

  /**
   * Validates the invariants.
   *
   * @throws InvalidValueException if a component is missing or the unit replaces itself
   */
  public Replacement {
    if (Stream.of(identifier, replacedBy, replacedAt).anyMatch(Objects::isNull)
        || identifier.equals(replacedBy)) {
      throw new InvalidValueException(REQUIRED_FORM);
    }
  }
}
