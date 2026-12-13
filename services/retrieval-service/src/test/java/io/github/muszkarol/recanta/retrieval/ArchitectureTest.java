package io.github.muszkarol.recanta.retrieval;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.retrieval", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsFrameworkFree = noClasses().that().resideInAPackage("..retrieval.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..", "java.sql..",
                    "..retrieval.application..", "..retrieval.adapter..");

    @ArchTest
    static final ArchRule applicationDoesNotUseAdapters = noClasses().that()
            .resideInAPackage("..retrieval.application..")
            .should().dependOnClassesThat().resideInAnyPackage("..retrieval.adapter..", "java.sql..",
                    "org.springframework.jdbc..", "org.springframework.kafka..", "org.springframework.ai..");
}
