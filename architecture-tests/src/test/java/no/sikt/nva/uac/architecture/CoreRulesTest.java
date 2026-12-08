package no.sikt.nva.uac.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static no.sikt.nva.uac.architecture.Core.CORE_CLASSES;
import static no.sikt.nva.uac.architecture.Core.SHARED;
import static no.sikt.nva.uac.architecture.ProductionClasses.assertHolds;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import java.time.InstantSource;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The rules of PLAN.md section 4 for core: plain Java, packaged by bounded context. */
class CoreRulesTest {

  private static final Set<String> NOW_METHODS = Set.of("now", "dateNow");

  private static final Set<String> SYSTEM_CLOCK_METHODS = Set.of("currentTimeMillis", "nanoTime");

  private static final DescribedPredicate<JavaMethodCall> SYSTEM_CLOCK_READS =
      describe("the method reads the system clock", CoreRulesTest::readsTheSystemClock);

  @Test
  void shouldKeepCoreFreeOfFrameworksAndInputOutput() {
    assertHolds(
        classes()
            .that(CORE_CLASSES)
            .should()
            .onlyDependOnClassesThat(
                CORE_CLASSES.or(
                    resideInAnyPackage("java.lang..", "java.util..", "java.time..", "java.math..")))
            .because("core is plain Java, with no frameworks, no I/O and no serialisation"));
  }

  @Test
  void shouldKeepSharedFreeOfBoundedContexts() {
    assertHolds(
        noClasses()
            .that()
            .resideInAPackage(SHARED)
            .should()
            .dependOnClassesThat(CORE_CLASSES.and(resideOutsideOfPackage(SHARED)))
            .because("every bounded context may use shared, so shared may use none of them"));
  }

  @Test
  void shouldKeepTopLevelPackagesFreeOfCycles() {
    assertHolds(
        slices()
            .matching("no.sikt.nva.uac.(*)..")
            .should()
            .beFreeOfCycles()
            .because("bounded contexts and adapters depend in one direction only"));
  }

  @Test
  void shouldReadTheTimeThroughAPortInCore() {
    assertHolds(
        noClasses()
            .that(CORE_CLASSES)
            .should()
            .callMethodWhere(SYSTEM_CLOCK_READS)
            .because("the clock is a driven port, so that core can be tested at any time"));
  }

  private static boolean readsTheSystemClock(JavaMethodCall call) {
    var method = call.getTarget();
    var owner = method.getOwner();
    var name = method.getName();
    var withoutClock =
        method.getRawParameterTypes().stream()
            .noneMatch(type -> type.isAssignableTo(InstantSource.class));
    var isNowWithoutClock =
        NOW_METHODS.contains(name)
            && owner.getPackageName().startsWith("java.time")
            && withoutClock;
    var isSystemClockFactory =
        owner.isAssignableTo(InstantSource.class)
            && (name.startsWith("system") || (name.startsWith("tick") && withoutClock));
    var isSystemTime = owner.isEquivalentTo(System.class) && SYSTEM_CLOCK_METHODS.contains(name);
    return isNowWithoutClock || isSystemClockFactory || isSystemTime;
  }
}
