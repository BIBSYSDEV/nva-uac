package no.sikt.nva.uac.organisation;

import java.util.Objects;
import java.util.Optional;
import no.sikt.nva.uac.organisation.FoundUnit.Gone;
import no.sikt.nva.uac.organisation.FoundUnit.Held;
import no.sikt.nva.uac.organisation.Succession.Successor;
import no.sikt.nva.uac.organisation.Succession.Unresolved;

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
      return unit.map(FindUnitUseCase::withoutSuccessor);
    }
    return switch (units.changeLogFrom(identifier).successionOf(identifier)) {
      case Successor(var successor) ->
          Optional.of(
              unit.<FoundUnit>map(held -> new Held(held, Optional.of(successor)))
                  .orElseGet(() -> new Gone(identifier, successor)));
      case Unresolved _ -> unit.map(FindUnitUseCase::withoutSuccessor);
    };
  }

  private static FoundUnit withoutSuccessor(Unit unit) {
    return new Held(unit, Optional.empty());
  }
}
