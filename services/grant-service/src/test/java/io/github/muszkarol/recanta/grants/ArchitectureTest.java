package io.github.muszkarol.recanta.grants;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.grants", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlain = noClasses().that().resideInAPackage("..grants.domain..")
            .should().dependOnClassesThat(resideInAnyPackage("org.springframework..", "..grants.application..",
                    "..grants.adapter..", "..commons..").and(resideOutsideOfPackage("..commons.error..")));

    @ArchTest
    static final ArchRule applicationIgnoresAdapters = noClasses().that().resideInAPackage("..grants.application..")
            .should().dependOnClassesThat().resideInAnyPackage("..grants.adapter..", "org.springframework.web..",
                    "org.springframework.jdbc..", "org.springframework.kafka..");
}
