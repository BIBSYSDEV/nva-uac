package no.sikt.nva.uac.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameEndingWith;
import static com.tngtech.archunit.lang.conditions.ArchConditions.onlyHaveDependenciesWhere;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static no.sikt.nva.uac.architecture.Core.ASSEMBLY;
import static no.sikt.nva.uac.architecture.Core.CORE_CLASSES;
import static no.sikt.nva.uac.architecture.Core.HTTP;
import static no.sikt.nva.uac.architecture.Core.MIGRATION;
import static no.sikt.nva.uac.architecture.Core.PERSISTENCE;
import static no.sikt.nva.uac.architecture.ProductionClasses.assertHolds;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.PackageMatcher;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The rules of PLAN.md section 4 for the adapters and their wiring. */
class AdapterRulesTest {

  private static final PackageMatcher TOP_LEVEL_PACKAGE =
      PackageMatcher.of("no.sikt.nva.uac.(*)..");

  private static final DescribedPredicate<JavaClass> USE_CASES =
      CORE_CLASSES.and(simpleNameEndingWith("UseCase")).as("are use cases");

  /**
   * Core interfaces that nothing in core implements. Adapters or the wiring implement them, as a
   * class or as a lambda, while a driving port has its use case in core.
   */
  private static final DescribedPredicate<JavaClass> DRIVEN_PORTS =
      describe(
          "are driven ports",
          javaClass ->
              javaClass.isInterface()
                  && CORE_CLASSES.test(javaClass)
                  && javaClass.getSubclasses().stream().noneMatch(CORE_CLASSES));

  private static final DescribedPredicate<JavaClass> PORT_IMPLEMENTATIONS =
      describe(
          "are adapter classes that implement a core interface",
          javaClass ->
              !CORE_CLASSES.test(javaClass)
                  && javaClass.getAllRawInterfaces().stream().anyMatch(CORE_CLASSES));

  /** An adapter may use its own classes, and a bounded context its own use cases. */
  private static final DescribedPredicate<Dependency> NO_IMPLEMENTATION_FROM_ELSEWHERE =
      describe(
          "the target is no use case or port implementation from another top-level package",
          dependency ->
              !USE_CASES.or(PORT_IMPLEMENTATIONS).test(dependency.getTargetClass())
                  || topLevelPackage(dependency.getOriginClass())
                      .equals(topLevelPackage(dependency.getTargetClass())));

  private static final DescribedPredicate<JavaMethodCall> ENVIRONMENT_READS =
      describe(
          "the method reads environment variables",
          call ->
              call.getTargetOwner().isEquivalentTo(System.class)
                  && "getenv".equals(call.getName()));

  @Test
  void shouldCallUseCasesThroughDrivingPortsOnly() {
    assertHolds(
        noClasses()
            .that()
            .resideInAPackage(HTTP)
            .should()
            .dependOnClassesThat(USE_CASES.or(DRIVEN_PORTS))
            .because("the HTTP adapter drives core through its driving ports"));
  }

  @Test
  void shouldNameImplementationsOnlyInTheAssembly() {
    assertHolds(
        classes()
            .that()
            .resideOutsideOfPackage(ASSEMBLY)
            .should(onlyHaveDependenciesWhere(NO_IMPLEMENTATION_FROM_ELSEWHERE))
            .because(
                "the assembly is the only place that knows which implementation stands behind"
                    + " each port"));
  }

  @Test
  void shouldKeepTheGeneratedTablesInThePersistenceAdapter() {
    assertHolds(
        noClasses()
            .that()
            .resideOutsideOfPackages(PERSISTENCE, MIGRATION)
            .should()
            .dependOnClassesThat()
            .resideInAPackage("no.sikt.nva.uac.persistence.jooq..")
            .because(
                "table types live in the persistence adapter; the migration loads the tables"
                    + " directly"));
  }

  @Test
  void shouldDeclareProducersInTheAssembly() {
    assertHolds(
        methods()
            .that()
            .areAnnotatedWith("jakarta.enterprise.inject.Produces")
            .should()
            .beDeclaredInClassesThat()
            .resideInAPackage(ASSEMBLY)
            .because("the assembly wires the adapters to the ports"));
  }

  @Test
  void shouldInjectThroughConstructors() {
    assertHolds(NO_CLASSES_SHOULD_USE_FIELD_INJECTION);
  }

  @Test
  void shouldReadConfigurationThroughConfigMappings() {
    assertHolds(
        noClasses()
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("org.eclipse.microprofile.config.inject.ConfigProperty")
            .orShould()
            .dependOnClassesThat()
            .haveFullyQualifiedName("org.eclipse.microprofile.config.ConfigProvider")
            .orShould()
            .dependOnClassesThat()
            .resideInAPackage("software.amazon.awssdk.services.ssm..")
            .because(
                "configuration is read through @ConfigMapping interfaces, and the deployment"
                    + " supplies the values"));
  }

  @Test
  void shouldReadNoEnvironmentVariablesOutsideTheMigration() {
    assertHolds(
        noClasses()
            .that()
            .resideOutsideOfPackage(MIGRATION)
            .should()
            .callMethodWhere(ENVIRONMENT_READS)
            .because(
                "the application is configured through @ConfigMapping interfaces; the migration"
                    + " is a command line tool"));
  }

  private static Optional<String> topLevelPackage(JavaClass javaClass) {
    return TOP_LEVEL_PACKAGE.match(javaClass.getPackageName()).map(result -> result.getGroup(1));
  }
}
