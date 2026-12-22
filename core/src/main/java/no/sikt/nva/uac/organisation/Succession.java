package no.sikt.nva.uac.organisation;

import no.sikt.nva.uac.shared.InvalidValueException;

/**
 * Where following the change log from an identifier leads: to a successor, or to the reason there
 * is none. The successor is the end of the chain, never the next step.
 */
public sealed interface Succession {

  /**
   * The chain ends in an active unit, which is the successor.
   *
   * @param identifier the identifier of that unit, never null
   */
  record Successor(UnitIdentifier identifier) implements Succession {

    public static final String REQUIRED_FORM = "A successor has an identifier";

    /**
     * Validates the invariant.
     *
     * @throws InvalidValueException if the identifier is missing
     */
    public Successor {
      if (identifier == null) {
        throw new InvalidValueException(REQUIRED_FORM);
      }
    }
  }

  /**
   * The chain leads to no successor.
   *
   * @param reason why there is none, never null
   */
  record Unresolved(Reason reason) implements Succession {

    public static final String REQUIRED_FORM = "A succession without a successor has a reason";

    /**
     * Validates the invariant.
     *
     * @throws InvalidValueException if the reason is missing
     */
    public Unresolved {
      if (reason == null) {
        throw new InvalidValueException(REQUIRED_FORM);
      }
    }
  }

  /** Why a walk along the change log found no successor. */
  enum Reason {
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
}
