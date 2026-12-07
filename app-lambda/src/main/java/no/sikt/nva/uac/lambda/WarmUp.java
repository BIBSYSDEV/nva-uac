package no.sikt.nva.uac.lambda;

import io.agroal.api.AgroalDataSource;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import no.sikt.nva.uac.organisation.FindUnit;
import no.sikt.nva.uac.organisation.UnitIdentifier;
import org.jboss.logging.Logger;

/**
 * Looks up one unit while the application starts. With SnapStart the application starts before the
 * snapshot is taken, so what the lookup loads and sets up is in the snapshot, and the first request
 * after a restore does not pay for it.
 *
 * <p>The lookup asks for an identifier no unit from Cristin can have. A failure is logged and the
 * application starts all the same: a snapshot is also taken when the database cannot be reached. No
 * connection is left in the pool, since a connection that is open in the snapshot is dead after the
 * restore.
 */
@ApplicationScoped
public class WarmUp {

  static final UnitIdentifier NEVER_A_UNIT = UnitIdentifier.parse("999999999.0.0.0");
  static final String FAILED = "The warm-up lookup failed; the first request pays for it instead";

  private static final Logger LOG = Logger.getLogger(WarmUp.class);

  void lookUpOnce(@Observes StartupEvent started, FindUnit findUnit, AgroalDataSource pool) {
    try {
      findUnit.byIdentifier(NEVER_A_UNIT);
    } catch (RuntimeException failure) {
      LOG.warn(FAILED, failure);
    } finally {
      pool.flush(AgroalDataSource.FlushMode.ALL);
    }
  }
}
