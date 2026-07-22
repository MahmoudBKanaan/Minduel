package com.minduel.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.io.Serializable;

@AnalyzeClasses(packages = "com.minduel", importOptions = ImportOption.DoNotIncludeTests.class)
final class NoJavaSerializationTest {
    @ArchTest
    static final ArchRule PRODUCTION_CODE_DOES_NOT_USE_JAVA_SERIALIZATION = noClasses()
            .should().implement(Serializable.class)
            .allowEmptyShould(true);
}
