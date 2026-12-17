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
package de.hawhhamburg.sysomat.archtest.fixtures;

/**
 * Violation fixture: uses {@code java.lang.Thread}, which is forbidden in
 * core and lang. Never executed, only imported by ArchUnit.
 */
public class ThreadFixture {

    /** Thread reference, the violation itself. */
    public final Thread thread = new Thread(() -> {
        // never started
    });
}