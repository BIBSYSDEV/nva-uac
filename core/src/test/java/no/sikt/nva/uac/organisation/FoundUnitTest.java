package no.sikt.nva.uac.organisation;

import static no.sikt.nva.uac.organisation.Units.institution;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import no.sikt.nva.uac.shared.InvalidValueException;
import org.junit.jupiter.api.Test;

class FoundUnitTest {

  private static final Unit ACTIVE_UNIT = institution("185.88.0.4", "En aktiv enhet");
  private static final UnitIdentifier SUCCESSOR = UnitIdentifier.parse("185.17.5.14");
  private static final UnitIdentifier GONE_UNIT = UnitIdentifier.parse("209.3.3.0");

  @Test
  void shouldRejectAnActiveUnitWithASuccessor() {
    var successor = Optional.of(SUCCESSOR);

    assertThatThrownBy(() -> FoundUnit.held(ACTIVE_UNIT, successor))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAUnitThatIsGoneWithoutASuccessor() {
    assertThatThrownBy(() -> new FoundUnit(GONE_UNIT, Optional.empty(), Optional.empty()))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAUnitOtherThanTheOneAskedFor() {
    var other = Optional.of(ACTIVE_UNIT);

    assertThatThrownBy(() -> new FoundUnit(GONE_UNIT, other, Optional.empty()))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingIdentifier() {
    UnitIdentifier missing = null;

    assertThatThrownBy(() -> FoundUnit.gone(missing, SUCCESSOR))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingUnitContainer() {
    Optional<Unit> missing = null;

    assertThatThrownBy(() -> new FoundUnit(GONE_UNIT, missing, Optional.of(SUCCESSOR)))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingSuccessorContainer() {
    Optional<UnitIdentifier> missing = null;

    assertThatThrownBy(() -> FoundUnit.held(ACTIVE_UNIT, missing))
        .isInstanceOf(InvalidValueException.class);
  }
}
