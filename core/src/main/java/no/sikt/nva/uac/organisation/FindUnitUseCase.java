package no.sikt.nva.uac.organisation;

import java.util.Objects;
import java.util.Optional;

/**
 * Implements {@link FindUnit} over a {@link UnitRepository}. An active unit is one read; a unit
 * that is not active, and an identifier that is no unit, are followed through the change log too.
 */
public final class FindUnitUseCase implements FindUnit {

  private static final String IDENTIFIER_REQUIRED = "An identifier is required to find a unit";

  private final UnitRepository units;

  public FindUnitUseCase(UnitRepository units) {
    this.units = Objects.requireNonNull(units, "A unit repository is required");
  }

  @Override
  public Optional<FoundUnit> byIdentifier(UnitIdentifier identifier) {
    var unit = units.find(Objects.requireNonNull(identifier, IDENTIFIER_REQUIRED));
    if (unit.filter(Unit::active).isPresent()) {
      return unit.map(active -> FoundUnit.held(active, Optional.empty()));
    }
    var successor = units.changeLogFrom(identifier).successionOf(identifier).successor();
    return unit.map(held -> FoundUnit.held(held, successor))
        .or(() -> successor.map(replacedBy -> FoundUnit.gone(identifier, replacedBy)));
  }
}
