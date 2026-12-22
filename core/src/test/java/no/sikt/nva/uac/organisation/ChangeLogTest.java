package no.sikt.nva.uac.organisation;

import static java.util.stream.Collectors.toMap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.stream.Stream;
import no.sikt.nva.uac.organisation.Succession.Reason;
import no.sikt.nva.uac.organisation.Succession.Successor;
import no.sikt.nva.uac.organisation.Succession.Unresolved;
import org.junit.jupiter.api.Test;

/**
 * The chains are from Cristin's test database on 17 December 2026, except where a test says it is
 * made up; the rings are from production.
 */
class ChangeLogTest {

  private static final LocalDateTime REPLACED_AT = LocalDateTime.of(2016, 1, 18, 10, 31, 7);
  private static final String SPLIT_UNIT = "184.11.70.0";
  private static final String GONE_UNIT = "209.3.3.0";
  private static final String ITS_SUCCESSOR = "209.3.2.0";

  @Test
  void shouldFindTheSuccessorOfAUnitThatIsGone() {
    var log = log(Map.of(ITS_SUCCESSOR, true), GONE_UNIT + ">" + ITS_SUCCESSOR);

    assertThat(log.successionOf(unit(GONE_UNIT))).isEqualTo(new Successor(unit(ITS_SUCCESSOR)));
  }

  @Test
  void shouldFindTheEndOfAChainThroughAnActiveUnit() {
    var log =
        log(
            Map.of("1900.10.0.0", true, "1900.0.0.0", true),
            "5836.0.0.0>1900.10.0.0",
            "1900.10.0.0>1900.0.0.0");

    assertThat(log.successionOf(unit("5836.0.0.0"))).isEqualTo(new Successor(unit("1900.0.0.0")));
  }

  @Test
  void shouldFollowAChainThroughIdentifiersThatAreGone() {
    // Made up: 209.3.4.0 is not in the log
    var log =
        log(Map.of(ITS_SUCCESSOR, true), "209.3.4.0>" + GONE_UNIT, GONE_UNIT + ">" + ITS_SUCCESSOR);

    assertThat(log.successionOf(unit("209.3.4.0"))).isEqualTo(new Successor(unit(ITS_SUCCESSOR)));
  }

  @Test
  void shouldFindNoSuccessorForAnIdentifierWithoutRows() {
    var log = log(Map.of(ITS_SUCCESSOR, true), GONE_UNIT + ">" + ITS_SUCCESSOR);

    assertThat(log.successionOf(unit("185.29.0.0"))).isEqualTo(new Unresolved(Reason.NOT_REPLACED));
  }

  @Test
  void shouldFindNoSuccessorForAUnitWithSeveralTargets() {
    var log =
        log(
            Map.of("184.11.21.0", true, "184.11.0.0", true),
            SPLIT_UNIT + ">184.11.21.0",
            SPLIT_UNIT + ">184.11.0.0");

    assertThat(log.successionOf(unit(SPLIT_UNIT)))
        .isEqualTo(new Unresolved(Reason.SEVERAL_TARGETS));
  }

  @Test
  void shouldFindNoSuccessorWhenALaterStepHasSeveralTargets() {
    var log =
        log(
            Map.of("184.11.21.0", true, "184.11.0.0", true),
            "184.11.70.1>" + SPLIT_UNIT,
            SPLIT_UNIT + ">184.11.21.0",
            SPLIT_UNIT + ">184.11.0.0");

    assertThat(log.successionOf(unit("184.11.70.1")))
        .isEqualTo(new Unresolved(Reason.SEVERAL_TARGETS));
  }

  @Test
  void shouldFindNoSuccessorInARing() {
    var log = log(Map.of(), "2057.96.0.0>7600.0.0.0", "7600.0.0.0>2057.96.0.0");

    assertThat(log.successionOf(unit("2057.96.0.0"))).isEqualTo(new Unresolved(Reason.RING));
  }

  @Test
  void shouldFindNoSuccessorWhenTheChainRunsIntoARing() {
    // Made up: 194.14.30.0 is not in the log; the ring of the other two is
    var log =
        log(
            Map.of("194.14.31.35", true),
            "194.14.30.0>194.14.31.35",
            "194.14.31.35>194.14.34.0",
            "194.14.34.0>194.14.31.35");

    assertThat(log.successionOf(unit("194.14.30.0"))).isEqualTo(new Unresolved(Reason.RING));
  }

  @Test
  void shouldFindNoSuccessorWhenTheChainEndsInAUnitThatIsNotActive() {
    // Made up, after a chain of 1615.10.10.0 in production that ends in a unit that is not listed
    var log = log(Map.of("1615.10.0.0", false), "1615.10.10.0>1615.10.0.0");

    assertThat(log.successionOf(unit("1615.10.10.0")))
        .isEqualTo(new Unresolved(Reason.END_NOT_ACTIVE));
  }

  @Test
  void shouldFindNoSuccessorWhenTheChainEndsInAnIdentifierThatIsNoUnit() {
    var log = log(Map.of(), "305.0.0.0>2057.91.0.0");

    assertThat(log.successionOf(unit("305.0.0.0"))).isEqualTo(new Unresolved(Reason.END_UNKNOWN));
  }

  @Test
  void shouldRejectAMissingIdentifier() {
    var log = log(Map.of());
    UnitIdentifier missing = null;

    assertThatThrownBy(() -> log.successionOf(missing)).isInstanceOf(NullPointerException.class);
  }

  /** A log of rows written as {@code identifier>replacedBy}, and the units known to be active. */
  private static ChangeLog log(Map<String, Boolean> activeByUnit, String... rows) {
    var replacements =
        Stream.of(rows)
            .map(row -> row.split(">"))
            .map(row -> new Replacement(unit(row[0]), unit(row[1]), REPLACED_AT))
            .toList();
    var active =
        activeByUnit.entrySet().stream()
            .collect(toMap(entry -> unit(entry.getKey()), Map.Entry::getValue));
    return new ChangeLog(replacements, active);
  }

  private static UnitIdentifier unit(String identifier) {
    return UnitIdentifier.parse(identifier);
  }
}
