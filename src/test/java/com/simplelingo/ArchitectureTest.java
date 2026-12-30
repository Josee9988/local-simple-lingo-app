package com.simplelingo;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.simplelingo", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainLogicIsFrameworkFree = noClasses()
            .that().resideInAnyPackage("..domain..", "..common.text..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..", "jakarta..", "org.hibernate..", "com.fasterxml..", "tools.jackson..");

    /** The learning logic only knows itself, the JDK and other pure domain code: never services, entities or the web. */
    @ArchTest
    static final ArchRule domainOnlyDependsOnDomain = classes()
            .that().resideInAnyPackage("..domain..", "..common.text..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("..domain..", "..common.text..", "java..");

    @ArchTest
    static final ArchRule servicesDoNotDependOnControllers = noClasses()
            .that().haveSimpleNameEndingWith("Service")
            .should().dependOnClassesThat().haveSimpleNameEndingWith("Controller")
            .because("controllers are entry points; services hold the logic");
}
