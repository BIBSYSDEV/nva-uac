package no.sikt.nva.uac.http.organisation;

import no.sikt.nva.uac.organisation.FoundUnit;
import no.sikt.nva.uac.organisation.FoundUnit.Gone;
import no.sikt.nva.uac.organisation.FoundUnit.Held;

/** The JSON representation of what a lookup found: a unit, or a unit that is gone. */
public sealed interface FoundUnitRepresentation
    permits UnitRepresentation, FormerUnitRepresentation {

  /** Projects what a lookup found onto its representation. */
  static FoundUnitRepresentation from(FoundUnit found) {
    return switch (found) {
      case Held(var unit, var replacedBy) -> UnitRepresentation.from(unit, replacedBy);
      case Gone gone -> FormerUnitRepresentation.from(gone);
    };
  }
}
