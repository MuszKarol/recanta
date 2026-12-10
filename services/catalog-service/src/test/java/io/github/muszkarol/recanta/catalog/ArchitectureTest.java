package io.github.muszkarol.recanta.catalog;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.catalog", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsFrameworkFree = noClasses().that().resideInAPackage("..catalog.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..", "java.sql..",
                    "..catalog.application..", "..catalog.adapter..");

    @ArchTest
    static final ArchRule applicationDoesNotUseAdapters = noClasses().that()
            .resideInAPackage("..catalog.application..")
            .should().dependOnClassesThat().resideInAPackage("..catalog.adapter..");
}
