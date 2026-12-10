package io.github.muszkarol.recanta.notifications;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.notifications",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlain = noClasses().that().resideInAPackage("..notifications.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..",
                    "..notifications.application..", "..notifications.adapter..");

    @ArchTest
    static final ArchRule applicationIgnoresAdapters = noClasses().that()
            .resideInAPackage("..notifications.application..").should().dependOnClassesThat()
            .resideInAnyPackage("..notifications.adapter..", "org.springframework.web..",
                    "org.springframework.jdbc..", "org.springframework.mail..");
}
