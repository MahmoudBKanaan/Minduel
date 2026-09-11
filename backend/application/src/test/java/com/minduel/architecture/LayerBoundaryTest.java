package com.minduel.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.minduel", importOptions = ImportOption.DoNotIncludeTests.class)
final class LayerBoundaryTest {
    @ArchTest
    static final ArchRule CORE_DOES_NOT_DEPEND_ON_INFRASTRUCTURE = noClasses()
            .that()
            .resideInAnyPackage("..api..", "..application..", "..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..infrastructure..")
            .because("infrastructure adapters implement inward-facing ports, while core code remains independent")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule DOMAIN_DOES_NOT_DEPEND_ON_OUTER_LAYERS = noClasses()
            .that()
            .resideInAnyPackage("..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..api..", "..application..", "..infrastructure..")
            .allowEmptyShould(true);
}
