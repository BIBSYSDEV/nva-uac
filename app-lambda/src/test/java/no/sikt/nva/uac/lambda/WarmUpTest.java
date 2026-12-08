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
  private static final int NEVER = Integer.MAX_VALUE;
  private static final int AT_ONCE = 0;

  private final List<Object> flushed = new ArrayList<>();

  @Test
  void shouldLookUpAnIdentifierNoUnitFromCristinCanHave() {
    var asked = new ArrayList<UnitIdentifier>();
    FindUnit recording =
        identifier -> {
          asked.add(identifier);
          return Optional.empty();
        };

    new WarmUp().lookUpOnce(null, recording, poolWith(1, AT_ONCE));

    assertThat(asked).containsExactly(WarmUp.NEVER_A_UNIT);
  }

  @Test
  void shouldEmptyThePoolAndCarryOnWhenTheLookupFails() {
    FindUnit failing =
        identifier -> {
          throw new IllegalStateException("The database cannot be reached");
        };

    new WarmUp().lookUpOnce(null, failing, poolWith(0, AT_ONCE));

    assertThat(flushed).containsExactly(FlushMode.ALL);
  }

  @Test
  void shouldWaitUntilThePoolHasClosedTheConnectionItOpened() {
    var questionsBeforeItIsClosed = 3;

    var emptied = new WarmUp().emptied(poolWith(1, questionsBeforeItIsClosed));

    assertThat(emptied).isTrue();
  }

  @Test
  void shouldGiveUpWhenItsPatienceIsSpent() {
    var emptied = new WarmUp(NO_PATIENCE).emptied(poolWith(1, NEVER));

    assertThat(emptied).isFalse();
  }

  @Test
  void shouldNotWaitForAPoolThatNeverConnected() {
    var emptied = new WarmUp(NO_PATIENCE).emptied(poolWith(0, NEVER));

    assertThat(emptied).isTrue();
  }

  /**
   * A pool that has opened the given number of connections and reports them closed once it has been
   * asked the given number of times.
   */
  private AgroalDataSource poolWith(int opened, int questionsBeforeTheyAreClosed) {
    var asked = new AtomicInteger();
    AgroalDataSourceMetrics metrics =
        new AgroalDataSourceMetrics() {
          @Override
          public long creationCount() {
            return opened;
          }

          @Override
          public long destroyCount() {
            return asked.getAndIncrement() < questionsBeforeTheyAreClosed ? 0 : opened;
          }
        };
    return (AgroalDataSource)
        Proxy.newProxyInstance(
            Thread.currentThread().getContextClassLoader(),
            new Class<?>[] {AgroalDataSource.class},
            (proxy, method, arguments) ->
                switch (method.getName()) {
                  case "getMetrics" -> metrics;
                  case "flush" -> flushed.add(arguments[0]);
                  default -> throw new UnsupportedOperationException(method.getName());
                });
  }
}
