package io.github.muszkarol.recanta.revocations;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.revocations",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlain = noClasses().that().resideInAPackage("..revocations.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "..revocations.application..",
                    "..revocations.adapter..");

    @ArchTest
    static final ArchRule applicationIgnoresAdapters = noClasses().that()
            .resideInAPackage("..revocations.application..").should().dependOnClassesThat()
            .resideInAnyPackage("..revocations.adapter..", "org.springframework.web..", "org.springframework.jdbc..");
}
