package io.github.muszkarol.recanta.agents;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.agents", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlain = noClasses().that().resideInAPackage("..agents.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "..agents.application..",
                    "..agents.adapter..");

    @ArchTest
    static final ArchRule applicationIgnoresAdapters = noClasses().that().resideInAPackage("..agents.application..")
            .should().dependOnClassesThat().resideInAnyPackage("..agents.adapter..", "org.springframework.web..",
                    "org.springframework.jdbc..");
}
