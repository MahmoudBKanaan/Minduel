package com.minduel.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.minduel", importOptions = ImportOption.DoNotIncludeTests.class)
final class NoEntityInApiTest {
    @ArchTest
    static final ArchRule API_CONTAINS_NO_PERSISTENCE_ENTITIES = noClasses()
            .that()
            .resideInAPackage("..api..")
            .should()
            .beAnnotatedWith("jakarta.persistence.Entity")
            .allowEmptyShould(true);
}
