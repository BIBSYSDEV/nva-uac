package no.sikt.nva.uac.organisation;

import java.util.List;
import java.util.Optional;
import no.sikt.nva.uac.shared.CountryCode;
import no.sikt.nva.uac.shared.Labels;
import no.sikt.nva.uac.shared.LanguageTag;
import no.sikt.nva.uac.shared.LanguageTaggedText;

/** Test data: well-formed units in Norway, named in Norwegian Bokmål, active unless said. */
public final class Units {

  private static final LanguageTag NORWEGIAN_BOKMAAL = new LanguageTag("nb");
  private static final CountryCode NORWAY = new CountryCode("NO");
  private static final boolean ACTIVE = true;

  private Units() {
    // NO-OP
  }

  /** An institution with the given dotted identifier and name, without an acronym. */
  public static Unit institution(String dottedIdentifier, String name) {
    return new Unit(
        UnitIdentifier.parse(dottedIdentifier),
        named(name),
        Optional.empty(),
        Optional.empty(),
        NORWAY,
        ACTIVE);
  }

  /** A unit with the given dotted identifier and name, directly under the given parent. */
  public static Unit unitWithin(Unit parent, String dottedIdentifier, String name) {
    return new Unit(
        UnitIdentifier.parse(dottedIdentifier),
        named(name),
        Optional.empty(),
        Optional.of(parent.identifier()),
        NORWAY,
        ACTIVE);
  }

  /** A unit that is not active, with the given identifier and name, under the given parent. */
  public static Unit inactiveUnitWithin(Unit parent, String dottedIdentifier, String name) {
    return new Unit(
        UnitIdentifier.parse(dottedIdentifier),
        named(name),
        Optional.empty(),
        Optional.of(parent.identifier()),
        NORWAY,
        false);
  }

  private static Labels named(String name) {
    return Labels.from(List.of(new LanguageTaggedText(NORWEGIAN_BOKMAAL, name)));
  }
}
