package no.sikt.nva.uac.organisation;

import static no.sikt.nva.uac.organisation.InMemoryUnitRepository.holding;
import static no.sikt.nva.uac.organisation.Units.inactiveUnitWithin;
import static no.sikt.nva.uac.organisation.Units.institution;
import static no.sikt.nva.uac.organisation.Units.unitWithin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import no.sikt.nva.uac.organisation.FoundUnit.Gone;
import no.sikt.nva.uac.organisation.FoundUnit.Held;
import org.junit.jupiter.api.Test;

class FindUnitUseCaseTest {

  private static final Unit UIO = institution("185.0.0.0", "Universitetet i Oslo");
  private static final Unit FACULTY_AT_UIO =
      unitWithin(UIO, "185.15.0.0", "Det matematisk-naturvitenskapelige fakultet");
  private static final UnitIdentifier UNKNOWN = UnitIdentifier.parse("185.99.0.0");
  private static final Unit SUCCESSOR = institution("1900.0.0.0", "En etterfølger");
  private static final Unit REPLACED_UNIT =
      inactiveUnitWithin(UIO, "5836.0.0.0", "En erstattet enhet");
  private static final Unit CLOSED = inactiveUnitWithin(UIO, "185.29.0.0", "En nedlagt enhet");
  private static final Unit MOVED_BUT_ACTIVE = unitWithin(UIO, "185.88.0.4", "En flyttet enhet");
  private static final UnitIdentifier GONE = UnitIdentifier.parse("209.3.3.0");
  private static final UnitIdentifier GONE_TO_NO_UNIT = UnitIdentifier.parse("305.0.0.0");
  private static final LocalDateTime REPLACED_AT = LocalDateTime.of(2016, 1, 18, 10, 31, 7);

  private final FindUnit findUnit =
      new FindUnitUseCase(
          holding(
              List.of(UIO, FACULTY_AT_UIO, SUCCESSOR, REPLACED_UNIT, CLOSED, MOVED_BUT_ACTIVE),
              List.of(
                  replaced(REPLACED_UNIT.identifier(), SUCCESSOR.identifier()),
                  replaced(MOVED_BUT_ACTIVE.identifier(), SUCCESSOR.identifier()),
                  replaced(GONE, SUCCESSOR.identifier()),
                  replaced(GONE_TO_NO_UNIT, UnitIdentifier.parse("2057.91.0.0")))));

  @Test
  void shouldRejectMissingRepository() {
    UnitRepository missing = null;

    assertThatThrownBy(() -> new FindUnitUseCase(missing)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void shouldRejectMissingIdentifier() {
    UnitIdentifier missing = null;

    assertThatThrownBy(() -> findUnit.byIdentifier(missing))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void shouldReturnEmptyWhenUnitIsUnknown() {
    var found = findUnit.byIdentifier(UNKNOWN);

    assertThat(found).isEmpty();
  }

  @Test
  void shouldReturnUnitWhenKnown() {
    var found = findUnit.byIdentifier(FACULTY_AT_UIO.identifier());

    assertThat(found).contains(new Held(FACULTY_AT_UIO, Optional.empty()));
  }

  @Test
  void shouldReturnAnActiveUnitWithoutTheSuccessorItsRowNames() {
    var found = findUnit.byIdentifier(MOVED_BUT_ACTIVE.identifier());

    assertThat(found).contains(new Held(MOVED_BUT_ACTIVE, Optional.empty()));
  }

  @Test
  void shouldReturnAUnitThatIsNotActiveWithItsSuccessor() {
    var found = findUnit.byIdentifier(REPLACED_UNIT.identifier());

    assertThat(found).contains(new Held(REPLACED_UNIT, Optional.of(SUCCESSOR.identifier())));
  }

  @Test
  void shouldReturnAUnitThatIsNotActiveWithoutASuccessorWhenThereIsNone() {
    var found = findUnit.byIdentifier(CLOSED.identifier());

    assertThat(found).contains(new Held(CLOSED, Optional.empty()));
  }

  @Test
  void shouldReturnAUnitThatIsGoneWithItsSuccessor() {
    var found = findUnit.byIdentifier(GONE);

    assertThat(found).contains(new Gone(GONE, SUCCESSOR.identifier()));
  }

  @Test
  void shouldReturnEmptyWhenAUnitThatIsGoneHasNoSuccessor() {
    var found = findUnit.byIdentifier(GONE_TO_NO_UNIT);

    assertThat(found).isEmpty();
  }

  private static Replacement replaced(UnitIdentifier identifier, UnitIdentifier replacedBy) {
    return new Replacement(identifier, replacedBy, REPLACED_AT);
  }
}
