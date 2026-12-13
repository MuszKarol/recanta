package io.github.muszkarol.recanta.access;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.access", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlain = noClasses().that().resideInAPackage("..access.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "..access.application..",
                    "..access.adapter..", "..commons..");

    @ArchTest
    static final ArchRule applicationIgnoresAdapters = noClasses().that().resideInAPackage("..access.application..")
            .should().dependOnClassesThat().resideInAnyPackage("..access.adapter..", "org.springframework.web..",
                    "org.springframework.jdbc..", "org.springframework.kafka..");
}
