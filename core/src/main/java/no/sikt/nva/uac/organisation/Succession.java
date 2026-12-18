package no.sikt.nva.uac.organisation;

import java.util.Optional;
import no.sikt.nva.uac.shared.InvalidValueException;

/**
 * Where following the change log from an identifier leads: to a successor, or to the reason there
 * is none. The successor is the end of the chain, never the next step.
 *
 * @param outcome what the walk found, never null
 * @param successor the active unit the chain ends in, present exactly when the outcome is {@link
 *     Outcome#SUCCESSOR}
 */
public record Succession(Outcome outcome, Optional<UnitIdentifier> successor) {

  public static final String REQUIRED_FORM =
      "A succession has an outcome, and a successor exactly when the outcome is one";

  /** What a walk along the change log found. */
  public enum Outcome {
    /** The chain ends in an active unit, which is the successor. */
    SUCCESSOR,
    /** The identifier has no row in the change log. */
    NOT_REPLACED,
    /** A step of the chain has more than one target, a split, which has no successor yet. */
    SEVERAL_TARGETS,
    /** The chain comes back to an identifier it has passed, so it has no end. */
    RING,
    /** The chain ends in a unit that is not active. */
    END_NOT_ACTIVE,
    /** The chain ends in an identifier that is no unit. */
    END_UNKNOWN
  }

  /**
   * Validates the invariants.
   *
   * @throws InvalidValueException if a component is missing, or the successor and the outcome
   *     disagree
   */
  public Succession {
    if (outcome == null
        || successor == null
        || successor.isPresent() != (outcome == Outcome.SUCCESSOR)) {
      throw new InvalidValueException(REQUIRED_FORM);
    }
  }

  /** The chain ends in the given active unit. */
  public static Succession found(UnitIdentifier successor) {
    return new Succession(Outcome.SUCCESSOR, Optional.of(successor));
  }

  /** The chain leads to no successor, for the given reason. */
  public static Succession none(Outcome reason) {
    return new Succession(reason, Optional.empty());
  }
}
