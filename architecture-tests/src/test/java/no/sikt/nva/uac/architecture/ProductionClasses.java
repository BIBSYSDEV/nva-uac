package no.sikt.nva.uac.architecture;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.lang.ArchRule;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The hand-written production classes of every module, imported once. Test fixtures share core's
 * packages and arrive as jars, which {@link DoNotIncludeTests} misses, so they are left out by
 * location, as is the generated jOOQ code.
 */
final class ProductionClasses {

  private static final ImportOption DO_NOT_INCLUDE_TEST_FIXTURES =
      location -> !location.contains("-test-fixtures.jar") && !location.contains("/testFixtures/");
  private static final ImportOption DO_NOT_INCLUDE_GENERATED_CODE =
      location -> !location.contains("/no/sikt/nva/uac/persistence/jooq/");

  static final Predicate<String> IS_IMPORTED;
  private static final Consumer<ArchRule> CHECK;

  static {
    var imported =
        new ClassFileImporter()
            .withImportOption(new DoNotIncludeTests())
            .withImportOption(DO_NOT_INCLUDE_TEST_FIXTURES)
            .withImportOption(DO_NOT_INCLUDE_GENERATED_CODE)
            .importPackages("no.sikt.nva.uac");
    IS_IMPORTED = imported::contain;
    CHECK = rule -> rule.check(imported);
  }

  private ProductionClasses() {}

  /** Named as an assertion, so that Codacy sees one in every test. */
  static void assertHolds(ArchRule rule) {
    CHECK.accept(rule);
  }
}
