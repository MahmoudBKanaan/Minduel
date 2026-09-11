package com.minduel.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.minduel", importOptions = ImportOption.DoNotIncludeTests.class)
final class NoJavaSerializationTest {
    @ArchTest
    static final ArchRule PRODUCTION_CODE_DOES_NOT_USE_JAVA_OBJECT_SERIALIZATION = noClasses()
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("java.io.ObjectInputStream")
            .orShould()
            .dependOnClassesThat()
            .haveFullyQualifiedName("java.io.ObjectOutputStream")
            .orShould()
            .dependOnClassesThat()
            .haveFullyQualifiedName("java.io.ObjectStreamClass")
            .because("native Java object deserialization is prohibited; Serializable JPA identifiers remain valid")
            .allowEmptyShould(true);
}
