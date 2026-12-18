package no.sikt.nva.uac.organisation;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import no.sikt.nva.uac.shared.InvalidValueException;
import org.junit.jupiter.api.Test;

class ReplacementTest {

  private static final UnitIdentifier GONE_UNIT = UnitIdentifier.parse("209.3.3.0");
  private static final UnitIdentifier SUCCESSOR = UnitIdentifier.parse("209.3.2.0");
  private static final LocalDateTime REPLACED_AT = LocalDateTime.of(2016, 1, 18, 10, 31, 7);

  @Test
  void shouldRejectAUnitReplacedByItself() {
    assertThatThrownBy(() -> new Replacement(GONE_UNIT, GONE_UNIT, REPLACED_AT))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingIdentifier() {
    UnitIdentifier missing = null;

    assertThatThrownBy(() -> new Replacement(missing, SUCCESSOR, REPLACED_AT))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingSuccessor() {
    UnitIdentifier missing = null;

    assertThatThrownBy(() -> new Replacement(GONE_UNIT, missing, REPLACED_AT))
        .isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldRejectAMissingTime() {
    LocalDateTime missing = null;

    assertThatThrownBy(() -> new Replacement(GONE_UNIT, SUCCESSOR, missing))
        .isInstanceOf(InvalidValueException.class);
  }
}
