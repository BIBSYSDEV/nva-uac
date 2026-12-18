package no.sikt.nva.uac.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import no.sikt.nva.uac.organisation.Succession.Outcome;
import no.sikt.nva.uac.shared.InvalidValueException;
import org.junit.jupiter.api.Test;

class SuccessionTest {

  private static final UnitIdentifier SUCCESSOR = UnitIdentifier.parse("209.3.2.0");

  @Test
  void shouldGiveTheSuccessorThatWasFound() {
    var succession = Succession.found(SUCCESSOR);

    assertThat(succession.successor()).contains(SUCCESSOR);
  }

  @Test
  void shouldGiveNoSuccessorWhenNoneWasFound() {
    var succession = Succession.none(Outcome.RING);

    assertThat(succession.successor()).isEmpty();
  }

  @Test
  void shouldRejectASuccessorWithAnOutcomeOfNone() {
    var successor = Optional.of(SUCCESSOR);

    assertThatThrownBy(() -> new Succession(Outcome.RING, successor))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectTheOutcomeOfASuccessorWithoutOne() {
    assertThatThrownBy(() -> new Succession(Outcome.SUCCESSOR, Optional.empty()))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingOutcome() {
    Outcome missing = null;

    assertThatThrownBy(() -> new Succession(missing, Optional.empty()))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingSuccessorContainer() {
    Optional<UnitIdentifier> missing = null;

    assertThatThrownBy(() -> new Succession(Outcome.RING, missing))
        .isInstanceOf(InvalidValueException.class);
  }
}
