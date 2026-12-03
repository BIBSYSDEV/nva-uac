package no.sikt.nva.uac.architecture;

import static java.util.function.Predicate.not;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Rules pass on classes they never see, so this proves the import reads what it should. */
class ProductionClassesTest {

  @Test
  void shouldImportAClassFromEveryModule() {
    var oneClassPerModule =
        List.of(
            "no.sikt.nva.uac.organisation.Unit",
            "no.sikt.nva.uac.http.organisation.OrganisationResource",
            "no.sikt.nva.uac.persistence.organisation.PostgresUnitRepository",
            "no.sikt.nva.uac.assembly.Assembly",
            "no.sikt.nva.uac.migration.organisation.UnitLoader");

    var missing = oneClassPerModule.stream().filter(not(ProductionClasses.ALL::contain)).toList();

    assertThat(missing).isEmpty();
  }

  @Test
  void shouldLeaveOutTestFixturesAndGeneratedCode() {
    var excluded =
        List.of(
            "no.sikt.nva.uac.organisation.InMemoryUnitRepository",
            "no.sikt.nva.uac.persistence.MigratedDatabase",
            "no.sikt.nva.uac.persistence.jooq.Tables");

    var imported = excluded.stream().filter(ProductionClasses.ALL::contain).toList();

    assertThat(imported).isEmpty();
  }
}
