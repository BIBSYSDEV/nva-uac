package no.sikt.nva.uac.organisation;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toUnmodifiableList;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import no.sikt.nva.uac.organisation.Succession.Reason;
import no.sikt.nva.uac.organisation.Succession.Successor;
import no.sikt.nva.uac.organisation.Succession.Unresolved;

/**
 * Rows of Cristin's change log, and which of the identifiers they lead to are active units.
 *
 * <p>A successor is found as the Cristin API finds it today: follow the rows from the identifier,
 * one step at a time, to an identifier that has none. That end is the successor if it is an active
 * unit. A step with more than one target and a chain that comes back on itself have no successor,
 * wherever in the chain they are. Whether the identifier itself is an active unit is for the caller
 * to judge, since an active unit is answered without a successor.
 */
public final class ChangeLog {

  private static final String IDENTIFIER_REQUIRED = "An identifier is required to follow the log";

  private final Map<UnitIdentifier, List<UnitIdentifier>> targets;
  private final Map<UnitIdentifier, Boolean> activeByUnit;

  /**
   * Holds the rows and what is known of the identifiers they lead to.
   *
   * @param replacements the rows, at least all those that can be reached from the identifiers that
   *     will be followed
   * @param activeByUnit whether each unit among the identifiers the rows lead to is active; an
   *     identifier missing here is no unit
   */
  public ChangeLog(
      Collection<Replacement> replacements, Map<UnitIdentifier, Boolean> activeByUnit) {
    this.targets =
        replacements.stream()
            .collect(
                groupingBy(
                    Replacement::identifier,
                    mapping(Replacement::replacedBy, toUnmodifiableList())));
    this.activeByUnit = Map.copyOf(activeByUnit);
  }

  /**
   * Follows the rows from the identifier to the end of its chain.
   *
   * @param identifier where the walk starts, never null
   * @return the successor, or the reason there is none
   */
  public Succession successionOf(UnitIdentifier identifier) {
    var passed = new HashSet<UnitIdentifier>();
    var current = Objects.requireNonNull(identifier, IDENTIFIER_REQUIRED);
    var next = targetsOf(current);
    while (next.size() == 1) {
      passed.add(current);
      current = next.getFirst();
      if (passed.contains(current)) {
        return new Unresolved(Reason.RING);
      }
      next = targetsOf(current);
    }
    if (!next.isEmpty()) {
      return new Unresolved(Reason.SEVERAL_TARGETS);
    }
    return current.equals(identifier) ? new Unresolved(Reason.NOT_REPLACED) : endingIn(current);
  }

  private Succession endingIn(UnitIdentifier end) {
    return Optional.ofNullable(activeByUnit.get(end))
        .<Succession>map(
            active -> active ? new Successor(end) : new Unresolved(Reason.END_NOT_ACTIVE))
        .orElseGet(() -> new Unresolved(Reason.END_UNKNOWN));
  }

  private List<UnitIdentifier> targetsOf(UnitIdentifier identifier) {
    return targets.getOrDefault(identifier, List.of());
  }
}
