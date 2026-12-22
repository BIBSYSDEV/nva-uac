package no.sikt.nva.uac.http.organisation;

import no.sikt.nva.uac.organisation.FoundUnit.Gone;

/**
 * The JSON representation of a unit that is gone from Cristin: its identifier and the unit that
 * took over. It has no name, parent or country of its own, and is never active.
 *
 * @param id the dotted identifier asked for
 * @param active always false
 * @param replacedBy the dotted identifier of the active unit its chain of changes ends in
 */
public record FormerUnitRepresentation(String id, boolean active, String replacedBy)
    implements FoundUnitRepresentation {

  /** Projects a unit that is gone onto its representation. */
  public static FormerUnitRepresentation from(Gone gone) {
    return new FormerUnitRepresentation(
        gone.identifier().toString(), false, gone.replacedBy().toString());
  }
}
