package io.github.muszkarol.recanta.recall;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.recall", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsFrameworkFree = noClasses().that().resideInAPackage("..recall.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..", "java.sql..",
                    "io.temporal..", "..recall.application..", "..recall.adapter..", "..recall.workflow..");

    @ArchTest
    static final ArchRule applicationDoesNotUseAdaptersOrTemporal = noClasses().that()
            .resideInAPackage("..recall.application..")
            .should().dependOnClassesThat().resideInAnyPackage("..recall.adapter..", "..recall.workflow..",
                    "io.temporal..", "java.sql..", "org.springframework.jdbc..", "org.springframework.web..",
                    "org.springframework.mail..");

    @ArchTest
    static final ArchRule workflowCodeStaysDeterministic = noClasses().that()
            .haveSimpleName("RecallWorkflowImpl")
            .should().dependOnClassesThat().resideInAnyPackage("..recall.adapter..", "org.springframework..",
                    "java.time.Clock", "java.util.concurrent..");
}
