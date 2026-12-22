package no.sikt.nva.uac.organisation;

import static no.sikt.nva.uac.organisation.Units.institution;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import no.sikt.nva.uac.organisation.FoundUnit.Gone;
import no.sikt.nva.uac.organisation.FoundUnit.Held;
import no.sikt.nva.uac.shared.InvalidValueException;
import org.junit.jupiter.api.Test;

class FoundUnitTest {

  private static final Unit ACTIVE_UNIT = institution("185.88.0.4", "En aktiv enhet");
  private static final UnitIdentifier SUCCESSOR = UnitIdentifier.parse("185.17.5.14");
  private static final UnitIdentifier GONE_UNIT = UnitIdentifier.parse("209.3.3.0");

  @Test
  void shouldRejectAnActiveUnitWithASuccessor() {
    var successor = Optional.of(SUCCESSOR);

    assertThatThrownBy(() -> new Held(ACTIVE_UNIT, successor))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingUnit() {
    Unit missing = null;

    assertThatThrownBy(() -> new Held(missing, Optional.empty()))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingSuccessorContainer() {
    Optional<UnitIdentifier> missing = null;

    assertThatThrownBy(() -> new Held(ACTIVE_UNIT, missing))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAUnitThatIsGoneWithoutAnIdentifier() {
    UnitIdentifier missing = null;

    assertThatThrownBy(() -> new Gone(missing, SUCCESSOR))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAUnitThatIsGoneWithoutASuccessor() {
    UnitIdentifier missing = null;

    assertThatThrownBy(() -> new Gone(GONE_UNIT, missing))
        .isInstanceOf(InvalidValueException.class);
  }
}
