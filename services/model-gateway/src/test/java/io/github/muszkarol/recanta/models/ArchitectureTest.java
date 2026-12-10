package io.github.muszkarol.recanta.models;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import io.github.muszkarol.recanta.models.application.GuardedModelInvoker;
import io.github.muszkarol.recanta.models.application.ModelClient;

@AnalyzeClasses(packages = "io.github.muszkarol.recanta.models", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlain = noClasses().that().resideInAPackage("..models.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "..models.application..",
                    "..models.adapter..");

    @ArchTest
    static final ArchRule applicationIgnoresAdapters = noClasses().that().resideInAPackage("..models.application..")
            .should().dependOnClassesThat().resideInAnyPackage("..models.adapter..", "org.springframework..");

    /** Model clients are reached only through the guard, which re-checks the classification. */
    @ArchTest
    static final ArchRule onlyTheGuardCallsModelClients = noClasses().that()
            .doNotBelongToAnyOf(GuardedModelInvoker.class).and().resideOutsideOfPackage("..models.adapter.client..")
            .should().callMethodWhere(DescribedPredicate.describe("a ModelClient method",
                    call -> call.getTarget().getOwner().isAssignableTo(ModelClient.class)));
}
