package no.sikt.nva.uac.http.organisation;

import static no.sikt.nva.uac.organisation.InMemoryUnitRepository.holding;
import static no.sikt.nva.uac.organisation.Units.institution;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.util.List;
import no.sikt.nva.uac.organisation.FindUnit;
import no.sikt.nva.uac.organisation.FindUnitUseCase;
import no.sikt.nva.uac.organisation.Unit;

/** Wires the organisation use cases over in-memory fixtures for the adapter tests. */
public class OrganisationTestWiring {

  private static final Unit UIO = institution("185.0.0.0", "Universitetet i Oslo");

  @Produces
  @ApplicationScoped
  public FindUnit findUnit() {
    return new FindUnitUseCase(holding(List.of(UIO)));
  }
}
