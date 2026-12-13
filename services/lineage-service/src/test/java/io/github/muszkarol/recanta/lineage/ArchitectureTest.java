package io.github.muszkarol.recanta.lineage;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.lineage", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule impactLogicIgnoresTransport = noClasses()
            .that().resideInAnyPackage("..lineage.impact..", "..lineage.graph..")
            .should().dependOnClassesThat().resideInAnyPackage("..lineage.web..", "..lineage.messaging..",
                    "org.springframework.web..", "org.springframework.kafka..", "org.springframework.http..");
}
