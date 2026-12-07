package no.sikt.nva.uac.lambda;

import static org.assertj.core.api.Assertions.assertThat;

import io.agroal.api.AgroalDataSource;
import io.agroal.api.AgroalDataSource.FlushMode;
import io.agroal.api.AgroalDataSourceMetrics;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import no.sikt.nva.uac.organisation.FindUnit;
import no.sikt.nva.uac.organisation.UnitIdentifier;
import org.junit.jupiter.api.Test;

class WarmUpTest {

  private static final Duration NO_PATIENCE = Duration.ZERO;
  private static final FindUnit NO_UNIT = identifier -> Optional.empty();

  private final List<Object> flushed = new ArrayList<>();
  private final AtomicInteger counted = new AtomicInteger();

  @Test
  void shouldLookUpAnIdentifierNoUnitFromCristinCanHave() {
    var asked = new ArrayList<UnitIdentifier>();
    FindUnit recording =
        identifier -> {
          asked.add(identifier);
          return Optional.empty();
        };

    new WarmUp().lookUpOnce(null, recording, poolClosingAfter(0));

    assertThat(asked).containsExactly(WarmUp.NEVER_A_UNIT);
  }

  @Test
  void shouldEmptyThePoolAndCarryOnWhenTheLookupFails() {
    FindUnit failing =
        identifier -> {
          throw new IllegalStateException("The database cannot be reached");
        };

    new WarmUp().lookUpOnce(null, failing, poolClosingAfter(0));

    assertThat(flushed).containsExactly(FlushMode.ALL);
  }

  @Test
  void shouldWaitUntilThePoolHasClosedItsConnections() {
    var questionsBeforeItIsEmpty = 3;

    new WarmUp().lookUpOnce(null, NO_UNIT, poolClosingAfter(questionsBeforeItIsEmpty));

    assertThat(counted).hasValueGreaterThan(questionsBeforeItIsEmpty);
  }

  @Test
  void shouldStopWaitingWhenItsPatienceIsSpent() {
    var onceToWaitAndOnceToWarn = 2;

    new WarmUp(NO_PATIENCE).lookUpOnce(null, NO_UNIT, poolClosingAfter(Integer.MAX_VALUE));

    assertThat(counted).hasValue(onceToWaitAndOnceToWarn);
  }

  /** A pool that reports one open connection the given number of times it is asked, then none. */
  private AgroalDataSource poolClosingAfter(int questions) {
    AgroalDataSourceMetrics metrics =
        new AgroalDataSourceMetrics() {
          @Override
          public long availableCount() {
            return counted.getAndIncrement() < questions ? 1 : 0;
          }
        };
    return (AgroalDataSource)
        Proxy.newProxyInstance(
            Thread.currentThread().getContextClassLoader(),
            new Class<?>[] {AgroalDataSource.class},
            (proxy, method, arguments) ->
                "getMetrics".equals(method.getName()) ? metrics : flushed.add(arguments[0]));
  }
}
