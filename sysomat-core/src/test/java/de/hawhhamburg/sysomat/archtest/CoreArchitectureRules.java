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

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.lang.ArchRule;
import java.util.ArrayList;
import java.util.List;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Architecture rules for {@code sysomat-core} and {@code sysomat-lang}
 * implementing the prohibitions of AGENTS.md section 3.2. Both modules must
 * stay compilable with TeaVM without modifications, so they may not use
 * Swing, file or network access, threads, concurrency utilities,
 * reflection-based runtime magic, or logging frameworks with native
 * bindings. {@code sealed} types and records in public APIs are also
 * forbidden; the record rule is expressed as "public classes must not be
 * records", the sealed rule is checked reflectively because ArchUnit does
 * not expose the sealed modifier (see {@link #sealedViolations}).
 */
public final class CoreArchitectureRules {

    /**
     * Package of the violation fixtures. Classes in this package are
     * excluded from production checks and are used by the fixture tests to
     * prove that the rules actually fire.
     */
    public static final String FIXTURE_PACKAGE_PATTERN = "de.hawhhamburg.sysomat.archtest..";

    private CoreArchitectureRules() {
    }

    /** No AWT, Swing or JavaFX dependencies. */
    public static final ArchRule NO_AWT_SWING_JAVAFX = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("java.awt..", "javax.swing..", "javafx..")
            .because("core and lang must compile with TeaVM (AGENTS.md 3.2)");

    /** No {@code java.io.File}, no {@code java.nio.file}, no {@code java.net}. */
    public static final ArchRule NO_FILE_NIO_NET = noClasses()
            .should().dependOnClassesThat()
            .haveFullyQualifiedName("java.io.File")
            .orShould().dependOnClassesThat()
            .resideInAnyPackage("java.nio.file..", "java.net..")
            .because("core and lang must compile with TeaVM (AGENTS.md 3.2)");

    /** No threads and no concurrency utilities. */
    public static final ArchRule NO_THREADS = noClasses()
            .should().dependOnClassesThat()
            .haveFullyQualifiedName("java.lang.Thread")
            .orShould().dependOnClassesThat()
            .resideInAPackage("java.util.concurrent..")
            .because("timing and IO belong to the UI module (AGENTS.md 3.2)");

    /** No logging frameworks with native bindings. */
    public static final ArchRule NO_NATIVE_LOGGING = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("org.apache.log4j..", "org.apache.logging.log4j..", "ch.qos.logback..")
            .because("core and lang must compile with TeaVM (AGENTS.md 3.2)");

    /** No reflection-based runtime magic: no Class.forName, setAccessible or Method.invoke. */
    public static final ArchRule NO_REFLECTION_MAGIC = noClasses()
            .should().callMethodWhere(callsMethodOf("java.lang.Class", "forName")
                    .or(callsMethodOf("java.lang.reflect.AccessibleObject", "setAccessible"))
                    .or(callsMethodOf("java.lang.reflect.Method", "invoke")))
            .because("core and lang must compile with TeaVM (AGENTS.md 3.2)");

    /** Records must not appear in public APIs. */
    public static final ArchRule NO_PUBLIC_RECORDS = classes()
            .that().arePublic()
            .should().notBeRecords()
            .allowEmptyShould(true)
            .because("records in public APIs are forbidden for TeaVM (AGENTS.md 3.2)");

    /** Core packages must not depend on lang or ui. */
    public static final ArchRule CORE_NOT_DEPENDENT_ON_LANG_OR_UI = noClasses()
            .that().resideInAnyPackage(
                    "de.hawhhamburg.sysomat.machine..",
                    "de.hawhhamburg.sysomat.kernel..",
                    "de.hawhhamburg.sysomat.scheduler..",
                    "de.hawhhamburg.sysomat.stats..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("de.hawhhamburg.sysomat.lang..", "de.hawhhamburg.sysomat.ui..")
            .allowEmptyShould(true)
            .because("lang depends on core, never the other way round (AGENTS.md 3.1)");

    /** Lang must not depend on ui. */
    public static final ArchRule LANG_NOT_DEPENDENT_ON_UI = noClasses()
            .that().resideInAPackage("de.hawhhamburg.sysomat.lang..")
            .should().dependOnClassesThat()
            .resideInAPackage("de.hawhhamburg.sysomat.ui..")
            .allowEmptyShould(true)
            .because("ui depends on lang, never the other way round (AGENTS.md 3.1)");

    /**
     * All rules that apply to both core and lang, in a stable order.
     */
    public static List<ArchRule> coreAndLangRules() {
        return List.of(NO_AWT_SWING_JAVAFX, NO_FILE_NIO_NET, NO_THREADS, NO_NATIVE_LOGGING,
                NO_REFLECTION_MAGIC, NO_PUBLIC_RECORDS, CORE_NOT_DEPENDENT_ON_LANG_OR_UI,
                LANG_NOT_DEPENDENT_ON_UI);
    }

    /**
     * Filters out the violation fixtures so that only production classes are
     * checked.
     *
     * @param imported all imported classes, production and fixtures
     * @return the imported classes without the fixture package
     */
    public static JavaClasses production(JavaClasses imported) {
        return imported.that(DescribedPredicate.not(resideInAPackage(FIXTURE_PACKAGE_PATTERN)));
    }

    /**
     * Checks the classes for the {@code sealed} modifier, which ArchUnit
     * does not expose, by loading them and asking {@link Class#isSealed()}.
     *
     * @param classes classes to check
     * @return names of the sealed classes, empty if there are none
     */
    public static List<String> sealedViolations(JavaClasses classes) {
        List<String> violations = new ArrayList<>();
        for (JavaClass javaClass : classes) {
            try {
                Class<?> loaded = Class.forName(javaClass.getName(), false,
                        CoreArchitectureRules.class.getClassLoader());
                if (loaded.isSealed()) {
                    violations.add(javaClass.getName());
                }
            } catch (ClassNotFoundException | LinkageError e) {
                // Not loadable in this context (for example a class of
                // another module); nothing to check here.
            }
        }
        return violations;
    }

    private static DescribedPredicate<JavaMethodCall> callsMethodOf(String ownerFullName, String methodName) {
        return new DescribedPredicate<>("call " + ownerFullName + "." + methodName + "()") {
            @Override
            public boolean test(JavaMethodCall call) {
                return methodName.equals(call.getName())
                        && call.getTargetOwner().getFullName().equals(ownerFullName);
            }
        };
    }
}