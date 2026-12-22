package no.sikt.nva.uac.organisation;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** A {@link UnitRepository} over fixed units and change log rows, for tests of the core. */
public final class InMemoryUnitRepository implements UnitRepository {

  private final Map<UnitIdentifier, Unit> byIdentifier;
  private final List<Replacement> replacements;

  private InMemoryUnitRepository(
      Map<UnitIdentifier, Unit> byIdentifier, List<Replacement> replacements) {
    this.byIdentifier = byIdentifier;
    this.replacements = replacements;
  }

  /**
   * Builds a repository holding exactly the given units.
   *
   * @throws IllegalStateException if two units share an identifier
   */
  public static InMemoryUnitRepository holding(Collection<Unit> units) {
    return holding(units, List.of());
  }

  /**
   * Builds a repository holding exactly the given units and change log rows.
   *
   * @throws IllegalStateException if two units share an identifier
   */
  public static InMemoryUnitRepository holding(
      Collection<Unit> units, Collection<Replacement> replacements) {
    return new InMemoryUnitRepository(
        units.stream().collect(Collectors.toUnmodifiableMap(Unit::identifier, Function.identity())),
        List.copyOf(replacements));
  }

  @Override
  public Optional<Unit> find(UnitIdentifier identifier) {
    return Optional.ofNullable(byIdentifier.get(identifier));
  }

  /** Every row it holds, which includes those reachable from the identifier. */
  @Override
  public ChangeLog changeLogFrom(UnitIdentifier identifier) {
    return new ChangeLog(
        replacements,
        byIdentifier.values().stream()
            .collect(Collectors.toUnmodifiableMap(Unit::identifier, Unit::active)));
  }
}
