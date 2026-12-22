package no.sikt.nva.uac.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import no.sikt.nva.uac.organisation.Succession.Reason;
import no.sikt.nva.uac.organisation.Succession.Successor;
import no.sikt.nva.uac.organisation.Succession.Unresolved;
import no.sikt.nva.uac.shared.InvalidValueException;
import org.junit.jupiter.api.Test;

class SuccessionTest {

  private static final UnitIdentifier END_OF_CHAIN = UnitIdentifier.parse("209.3.2.0");

  @Test
  void shouldNameTheSuccessor() {
    var succession = new Successor(END_OF_CHAIN);

    assertThat(succession.identifier()).isEqualTo(END_OF_CHAIN);
  }

  @Test
  void shouldTellWhyThereIsNoSuccessor() {
    var succession = new Unresolved(Reason.RING);

    assertThat(succession.reason()).isEqualTo(Reason.RING);
  }

  @Test
  void shouldRejectASuccessorWithoutAnIdentifier() {
    UnitIdentifier missing = null;

    assertThatThrownBy(() -> new Successor(missing)).isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingSuccessorWithoutAReason() {
    Reason missing = null;

    assertThatThrownBy(() -> new Unresolved(missing)).isInstanceOf(InvalidValueException.class);
  }
}
