package com.example.bank;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Vigila los límites: entre contextos, según el mapa de contextos, y entre las capas de cada uno. */
class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages("com.example.bank");

    @Test
    void contextsRespectTheContextMap() {
        ApplicationModules.of(BankApplication.class).verify();
    }

    @Test
    void theDomainIsPlainJava() {
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..",
                        "org.hibernate..", "tools.jackson..", "..application..", "..infrastructure..", "..web..",
                        "..shared.spring..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    void useCasesDoNotKnowTheOuterLayers() {
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..", "..web..",
                        "jakarta.persistence..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }
}
