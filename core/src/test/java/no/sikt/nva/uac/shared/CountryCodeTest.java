package no.sikt.nva.uac.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CountryCodeTest {

  @Test
  void shouldRejectNull() {
    String missing = null;

    assertThatThrownBy(() -> new CountryCode(missing)).isInstanceOf(InvalidValueException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "N", "no", "No", "NOR", "N0", " NO", "NO ", "ÆØ", "N-"})
  void shouldRejectMalformedCode(String malformed) {
    assertThatThrownBy(() -> new CountryCode(malformed)).isInstanceOf(InvalidValueException.class);
  }

  @Test
  void shouldNotEchoInputInErrorMessage() {
    var hostile = "<b>";

    assertThatThrownBy(() -> new CountryCode(hostile)).hasMessageNotContaining(hostile);
  }

  @ParameterizedTest
  @ValueSource(strings = {"NO", "SE", "GB", "XK", "YU"})
  void shouldAcceptTwoCapitalLetters(String wellFormed) {
    var code = new CountryCode(wellFormed);

    assertThat(code).hasToString(wellFormed);
  }
}
