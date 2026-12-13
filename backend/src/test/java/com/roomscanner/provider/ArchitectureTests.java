package com.roomscanner.provider;

import java.util.stream.Collectors;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.stereotype.Service;

import static org.assertj.core.api.Assertions.assertThat;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ArchitectureTests {
    @Test
    void moduleBoundariesAreClosedAndAcyclic() {
        var modules = ApplicationModules.of(BackendApplication.class);
        modules.verify();
        assertThat(modules.stream().map(ApplicationModule::getName).collect(Collectors.toSet()))
                .containsExactlyInAnyOrder("auth", "profile", "property", "discount", "booking",
                        "payment", "search", "rating", "event", "platform");
    }

    @Test
    void controllersCannotSkipTheServiceInterface() {
        var classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.roomscanner.provider");
        noClasses().that().resideInAPackage("..internal.controller..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..internal.repository..", "..internal.domain..")
                .check(classes);
        noClasses().that().resideInAPackage("..internal.controller..")
                .should().dependOnClassesThat().areAnnotatedWith(Service.class)
                .check(classes);
    }
}
