package no.sikt.nva.uac.http.organisation;

import no.sikt.nva.uac.organisation.FoundUnit;

/** The JSON representation of what a lookup found: a unit, or a unit that is gone. */
public sealed interface FoundUnitRepresentation
    permits UnitRepresentation, FormerUnitRepresentation {

  /** Projects what a lookup found onto its representation. */
  static FoundUnitRepresentation from(FoundUnit found) {
    return found
        .unit()
        .<FoundUnitRepresentation>map(unit -> UnitRepresentation.from(unit, found.replacedBy()))
        .orElseGet(() -> FormerUnitRepresentation.from(found));
  }
}
