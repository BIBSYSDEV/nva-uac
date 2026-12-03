package no.sikt.nva.uac.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;

/**
 * Core has no root package of its own: its bounded contexts sit next to the adapters, directly
 * under {@code no.sikt.nva.uac}. It is therefore everything outside the adapter and application
 * packages, so that a new bounded context is checked from its first class. A new adapter module
 * adds its root package to {@link #OUTSIDE_CORE}; until it does, the core rules fail on its
 * framework imports.
 */
final class Core {

  static final String ROOT = "no.sikt.nva.uac..";
  static final String HTTP = "no.sikt.nva.uac.http..";
  static final String PERSISTENCE = "no.sikt.nva.uac.persistence..";
  static final String ASSEMBLY = "no.sikt.nva.uac.assembly..";
  static final String MIGRATION = "no.sikt.nva.uac.migration..";
  static final String SHARED = "no.sikt.nva.uac.shared..";

  private static final String[] OUTSIDE_CORE = {
    HTTP,
    PERSISTENCE,
    ASSEMBLY,
    MIGRATION,
    "no.sikt.nva.uac.lambda..",
    "no.sikt.nva.uac.server..",
    "no.sikt.nva.uac.testing..",
    "no.sikt.nva.uac.architecture.."
  };

  static final DescribedPredicate<JavaClass> CORE_CLASSES =
      resideInAPackage(ROOT).and(resideOutsideOfPackages(OUTSIDE_CORE)).as("are in core");

  private Core() {}
}
