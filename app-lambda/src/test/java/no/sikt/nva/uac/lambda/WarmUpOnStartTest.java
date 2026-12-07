package no.sikt.nva.uac.lambda;

import static org.assertj.core.api.Assertions.assertThat;

import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

/** The warm-up as the application runs it when it starts, against PostgreSQL in Docker. */
@QuarkusTest
class WarmUpOnStartTest {

  @Inject AgroalDataSource pool;

  @Test
  void shouldHaveClosedTheConnectionItOpened() {
    assertThat(pool.getMetrics().destroyCount()).isPositive();
  }
}
