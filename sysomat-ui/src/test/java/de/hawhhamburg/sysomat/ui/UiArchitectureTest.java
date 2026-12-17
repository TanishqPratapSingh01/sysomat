/*
 * This file is part of Sys-O-Mat.
 *
 * Sys-O-Mat is free software: you can redistribute it and/or modify it
 * under the terms of the European Union Public Licence (EUPL) v1.2.
 * You may obtain a copy of the Licence at
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * SPDX-License-Identifier: EUPL-1.2
 */
package de.hawhhamburg.sysomat.ui;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Architecture check for {@code sysomat-ui}: packages whose name contains
 * {@code internal} are off limits for the UI module (AGENTS.md section
 * 3.2). The UI module itself may use Swing and files; those prohibitions
 * apply to core and lang only.
 */
class UiArchitectureTest {

    /** UI code must not touch internal packages of core and lang. */
    public static final ArchRule NO_INTERNAL_PACKAGES = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("de.hawhhamburg.sysomat..internal..")
            .because("packages containing internal are off limits for the UI module (AGENTS.md 3.2)");

    @Test
    @DisplayName("UI code does not depend on internal packages")
    void uiDoesNotDependOnInternalPackages() {
        NO_INTERNAL_PACKAGES.check(new ClassFileImporter().importPackages("de.hawhhamburg.sysomat"));
    }
}