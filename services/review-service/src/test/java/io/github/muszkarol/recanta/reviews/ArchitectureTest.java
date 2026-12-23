package io.github.muszkarol.recanta.reviews;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.reviews", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlain = noClasses().that().resideInAPackage("..reviews.domain..")
            .should().dependOnClassesThat(resideInAnyPackage("org.springframework..", "..reviews.application..",
                    "..reviews.adapter..", "..commons..").and(resideOutsideOfPackage("..commons.error..")));

    @ArchTest
    static final ArchRule applicationIgnoresAdapters = noClasses().that().resideInAPackage("..reviews.application..")
            .should().dependOnClassesThat().resideInAnyPackage("..reviews.adapter..", "org.springframework.web..",
                    "org.springframework.jdbc..", "org.springframework.kafka..");
}
