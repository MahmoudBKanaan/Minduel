package com.minduel.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.minduel", importOptions = ImportOption.DoNotIncludeTests.class)
final class ModuleBoundaryTest {
    @ArchTest
    static final ArchRule DOMAIN_MODULES_DO_NOT_DEPEND_ON_BOOTSTRAP_CONFIGURATION = noClasses()
            .that()
            .resideInAnyPackage(
                    "com.minduel.identity..",
                    "com.minduel.consent..",
                    "com.minduel.profile..",
                    "com.minduel.assessment..",
                    "com.minduel.catalogue..",
                    "com.minduel.matchmaking..",
                    "com.minduel.battle..",
                    "com.minduel.progression..",
                    "com.minduel.safety..",
                    "com.minduel.privacy..",
                    "com.minduel.notification..",
                    "com.minduel.administration..",
                    "com.minduel.analytics..",
                    "com.minduel.audit..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("com.minduel.config..")
            .allowEmptyShould(true);
}
