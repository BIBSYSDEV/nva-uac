package no.sikt.nva.uac.organisation;

import java.util.Optional;

/**
 * Driving port: look up one organisational unit by its public identifier.
 *
 * <p>Parsing and validating the textual identifier is the caller's responsibility; see {@link
 * UnitIdentifier#parse(String)}.
 */
public interface FindUnit {

  /**
   * Finds the unit with the given identifier, with its successor when it is not active, or the
   * successor of a unit that is gone, which only the change log still names.
   *
   * @param identifier the identifier, never null
   * @return what was found, or empty when no unit has that identifier and no successor is found
   * @throws NullPointerException if {@code identifier} is null
   */
  Optional<FoundUnit> byIdentifier(UnitIdentifier identifier);
}
