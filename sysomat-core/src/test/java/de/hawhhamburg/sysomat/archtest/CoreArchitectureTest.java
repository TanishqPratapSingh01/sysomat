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
package de.hawhhamburg.sysomat.archtest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import de.hawhhamburg.sysomat.archtest.fixtures.AwtFixture;
import de.hawhhamburg.sysomat.archtest.fixtures.FileFixture;
import de.hawhhamburg.sysomat.archtest.fixtures.PublicRecordFixture;
import de.hawhhamburg.sysomat.archtest.fixtures.ReflectFixture;
import de.hawhhamburg.sysomat.archtest.fixtures.SealedFixture;
import de.hawhhamburg.sysomat.archtest.fixtures.ThreadFixture;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Architecture checks for {@code sysomat-core}: the prohibitions of
 * AGENTS.md section 3.2 must hold for all production classes, and every
 * rule must demonstrably fire on a violating fixture (T0.2 acceptance).
 */
class CoreArchitectureTest {

    private static final ClassFileImporter IMPORTER = new ClassFileImporter();

    private static JavaClasses productionClasses() {
        return CoreArchitectureRules.production(
                IMPORTER.importPackages("de.hawhhamburg.sysomat"));
    }

    @Test
    @DisplayName("core production code respects all AGENTS.md 3.2 prohibitions")
    void coreProductionCodeRespectsAllProhibitions() {
        JavaClasses production = productionClasses();
        for (ArchRule rule : CoreArchitectureRules.coreAndLangRules()) {
            rule.check(production);
        }
        assertTrue(CoreArchitectureRules.sealedViolations(production).isEmpty(),
                "sealed classes are forbidden: " + CoreArchitectureRules.sealedViolations(production));
    }

    @Test
    @DisplayName("NO_AWT_SWING_JAVAFX fires on an AWT fixture")
    void awtRuleFiresOnFixture() {
        assertFires(CoreArchitectureRules.NO_AWT_SWING_JAVAFX, AwtFixture.class);
    }

    @Test
    @DisplayName("NO_FILE_NIO_NET fires on a java.io.File fixture")
    void fileRuleFiresOnFixture() {
        assertFires(CoreArchitectureRules.NO_FILE_NIO_NET, FileFixture.class);
    }

    @Test
    @DisplayName("NO_THREADS fires on a Thread fixture")
    void threadRuleFiresOnFixture() {
        assertFires(CoreArchitectureRules.NO_THREADS, ThreadFixture.class);
    }

    @Test
    @DisplayName("NO_REFLECTION_MAGIC fires on a reflection fixture")
    void reflectionRuleFiresOnFixture() {
        assertFires(CoreArchitectureRules.NO_REFLECTION_MAGIC, ReflectFixture.class);
    }

    @Test
    @DisplayName("NO_PUBLIC_RECORDS fires on a public record fixture")
    void publicRecordRuleFiresOnFixture() {
        assertFires(CoreArchitectureRules.NO_PUBLIC_RECORDS, PublicRecordFixture.class);
    }

    @Test
    @DisplayName("the sealed check fires on a sealed fixture")
    void sealedCheckFiresOnFixture() {
        JavaClasses fixture = IMPORTER.importClasses(SealedFixture.class, SealedFixture.Round.class);
        List<String> violations = CoreArchitectureRules.sealedViolations(fixture);
        assertFalse(violations.isEmpty(), "the sealed check must detect SealedFixture");
        assertTrue(violations.contains(SealedFixture.class.getName()));
    }

    @Test
    @DisplayName("no production class is sealed")
    void noProductionClassIsSealed() {
        assertEquals(List.of(), CoreArchitectureRules.sealedViolations(productionClasses()));
    }

    private static void assertFires(ArchRule rule, Class<?> fixture) {
        JavaClasses classes = IMPORTER.importClasses(fixture);
        assertThrows(AssertionError.class, () -> rule.check(classes),
                "rule must fire on " + fixture.getName());
    }
}