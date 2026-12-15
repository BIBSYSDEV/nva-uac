package no.sikt.nva.uac.shared;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A country, given by a code in the form of ISO 3166-1 alpha-2, such as {@code NO} or {@code SE}.
 *
 * <p>Only the form is checked: two capital letters A to Z. Whether a code is assigned is not
 * checked, so a code that has been withdrawn is kept as it is; the countries themselves are
 * reference data.
 *
 * @param value the code
 */
public record CountryCode(String value) {

  public static final String REQUIRED_FORM = "A country code is two capital letters A to Z";

  private static final Pattern WELL_FORMED = Pattern.compile("[A-Z]{2}");

  /**
   * Validates the form.
   *
   * @throws InvalidValueException if {@code value} is null or not two capital letters
   */
  public CountryCode {
    if (Objects.isNull(value) || !WELL_FORMED.matcher(value).matches()) {
      throw new InvalidValueException(REQUIRED_FORM);
    }
  }

  @Override
  public String toString() {
    return value;
  }
}
