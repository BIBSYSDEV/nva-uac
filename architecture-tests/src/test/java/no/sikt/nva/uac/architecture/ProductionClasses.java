package no.sikt.nva.uac.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.core.importer.Location;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The hand-written production classes of every module, imported once per test run. Test fixtures
 * share packages with core and reach the classpath as jars, which {@link DoNotIncludeTests} does
 * not recognise, so they are left out by location, like the generated jOOQ classes.
 */
@SuppressWarnings("PMD.LooseCoupling")
final class ProductionClasses {

  static final JavaClasses ALL =
      new ClassFileImporter()
          .withImportOption(new DoNotIncludeTests())
          .withImportOption(new DoNotIncludeTestFixtures())
          .withImportOption(new DoNotIncludeGeneratedCode())
          .importPackages("no.sikt.nva.uac");

  private ProductionClasses() {}

  /** Fails with every violation of the rule among the production classes. */
  static void assertHolds(ArchRule rule) {
    rule.check(ALL);
  }

  private static final class DoNotIncludeTestFixtures implements ImportOption {

    @Override
    public boolean includes(Location location) {
      return !location.contains("-test-fixtures.jar") && !location.contains("/testFixtures/");
    }
  }

  private static final class DoNotIncludeGeneratedCode implements ImportOption {

    @Override
    public boolean includes(Location location) {
      return !location.contains("/no/sikt/nva/uac/persistence/jooq/");
    }
  }
}
