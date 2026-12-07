package no.sikt.nva.uac.lambda;

import static org.assertj.core.api.Assertions.assertThat;

import io.agroal.api.AgroalDataSource;
import io.agroal.api.AgroalDataSource.FlushMode;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import no.sikt.nva.uac.organisation.UnitIdentifier;
import org.junit.jupiter.api.Test;

class WarmUpTest {

  private final List<Object> flushed = new ArrayList<>();
  private final AgroalDataSource pool =
      (AgroalDataSource)
          Proxy.newProxyInstance(
              Thread.currentThread().getContextClassLoader(),
              new Class<?>[] {AgroalDataSource.class},
              (proxy, method, arguments) -> flushed.add(arguments[0]));

  @Test
  void shouldLookUpAnIdentifierNoUnitFromCristinCanHave() {
    var asked = new ArrayList<UnitIdentifier>();

    new WarmUp()
        .lookUpOnce(
            null,
            identifier -> {
              asked.add(identifier);
              return Optional.empty();
            },
            pool);

    assertThat(asked).containsExactly(WarmUp.NEVER_A_UNIT);
  }

  @Test
  void shouldLeaveNoConnectionInThePool() {
    new WarmUp().lookUpOnce(null, identifier -> Optional.empty(), pool);

    assertThat(flushed).containsExactly(FlushMode.ALL);
  }

  @Test
  void shouldEmptyThePoolAndCarryOnWhenTheLookupFails() {
    new WarmUp()
        .lookUpOnce(
            null,
            identifier -> {
              throw new IllegalStateException("The database cannot be reached");
            },
            pool);

    assertThat(flushed).containsExactly(FlushMode.ALL);
  }
}
