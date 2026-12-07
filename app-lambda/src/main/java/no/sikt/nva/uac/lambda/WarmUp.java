package no.sikt.nva.uac.lambda;

import io.agroal.api.AgroalDataSource;
import io.agroal.api.AgroalDataSourceMetrics;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import java.time.Duration;
import java.util.concurrent.locks.LockSupport;
import no.sikt.nva.uac.organisation.FindUnit;
import no.sikt.nva.uac.organisation.UnitIdentifier;
import org.jboss.logging.Logger;

/**
 * Looks up one unit while the application starts. With SnapStart the application starts before the
 * snapshot is taken, so what the lookup loads and sets up is in the snapshot, and the first request
 * after a restore does not pay for it.
 *
 * <p>The lookup asks for an identifier no unit from Cristin can have. A failure is logged and the
 * application starts all the same: a snapshot is also taken when the database cannot be reached.
 * The pool is emptied afterwards, and the start waits until it is, since a connection that is open
 * in the snapshot is dead after the restore. The pool counts its connections only when {@code
 * quarkus.datasource.jdbc.metrics.enabled} is set.
 */
@ApplicationScoped
public class WarmUp {

  static final UnitIdentifier NEVER_A_UNIT = UnitIdentifier.parse("999999999.0.0.0");
  static final String FAILED = "The warm-up lookup failed; the first request pays for it instead";
  static final String STILL_OPEN =
      "The pool still held a connection when the warm-up gave up waiting; it is dead after a"
          + " restore";

  private static final Logger LOG = Logger.getLogger(WarmUp.class);
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final Duration PAUSE = Duration.ofMillis(10);

  private final Duration patience;

  public WarmUp() {
    this(PATIENCE);
  }

  WarmUp(Duration patience) {
    this.patience = patience;
  }

  void lookUpOnce(@Observes StartupEvent started, FindUnit findUnit, AgroalDataSource pool) {
    try {
      findUnit.byIdentifier(NEVER_A_UNIT);
    } catch (RuntimeException failure) {
      LOG.warn(FAILED, failure);
    } finally {
      empty(pool);
    }
  }

  private void empty(AgroalDataSource pool) {
    // The pool closes its connections on a thread of its own, so the flush returns before they
    // are closed
    pool.flush(AgroalDataSource.FlushMode.ALL);
    var deadline = System.nanoTime() + patience.toNanos();
    while (holdsConnections(pool.getMetrics()) && System.nanoTime() < deadline) {
      LockSupport.parkNanos(PAUSE.toNanos());
    }
    if (holdsConnections(pool.getMetrics())) {
      LOG.warn(STILL_OPEN);
    }
  }

  private static boolean holdsConnections(AgroalDataSourceMetrics pool) {
    return pool.activeCount() + pool.availableCount() > 0;
  }
}
