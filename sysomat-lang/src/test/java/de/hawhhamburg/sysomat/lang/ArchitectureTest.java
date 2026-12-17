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
package de.hawhhamburg.sysomat.lang;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import de.hawhhamburg.sysomat.archtest.CoreArchitectureRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Architecture checks for {@code sysomat-lang}: the prohibitions of
 * AGENTS.md section 3.2 apply to lang as well as to core. The rules and
 * the violation fixtures are shared with core via its test jar.
 */
class ArchitectureTest {

    @Test
    @DisplayName("core and lang production code respects all AGENTS.md 3.2 prohibitions")
    void productionCodeRespectsAllProhibitions() {
        JavaClasses production = CoreArchitectureRules.production(
                new ClassFileImporter().importPackages("de.hawhhamburg.sysomat"));
        for (ArchRule rule : CoreArchitectureRules.coreAndLangRules()) {
            rule.check(production);
        }
        assertTrue(CoreArchitectureRules.sealedViolations(production).isEmpty(),
                "sealed classes are forbidden: " + CoreArchitectureRules.sealedViolations(production));
    }
}