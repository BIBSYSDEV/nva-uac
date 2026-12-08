package no.sikt.nva.uac.lambda;

import static org.assertj.core.api.Assertions.assertThat;

import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

/**
 * The warm-up as the application runs it when it starts, against PostgreSQL in Docker. The wait
 * reads the pool's counters, and they answer zero unless they are switched on; this proves that
 * they are, and that the connection the warm-up opened gets closed. It cannot tell when.
 */
@QuarkusTest
class WarmUpOnStartTest {

  @Inject AgroalDataSource pool;

  @Test
  void shouldCountTheConnectionItOpenedAsClosed() {
    assertThat(pool.getMetrics().destroyCount()).isPositive();
  }
}
