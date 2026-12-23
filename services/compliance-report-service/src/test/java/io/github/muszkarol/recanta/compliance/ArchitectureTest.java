package io.github.muszkarol.recanta.compliance;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.compliance",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlain = noClasses().that().resideInAPackage("..compliance.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "org.docx4j..",
                    "..compliance.application..", "..compliance.adapter..");

    @ArchTest
    static final ArchRule applicationIgnoresAdapters = noClasses().that()
            .resideInAPackage("..compliance.application..").should().dependOnClassesThat()
            .resideInAnyPackage("..compliance.adapter..", "org.springframework.web..", "org.springframework.jdbc..",
                    "org.docx4j..", "software.amazon..");
}
