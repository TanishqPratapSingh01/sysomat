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

import java.lang.reflect.Method;

/**
 * Violation fixture: uses reflection-based runtime magic
 * ({@code Class.forName}, {@code setAccessible}, {@code Method.invoke}),
 * which is forbidden in core and lang. Never executed, only imported by
 * ArchUnit.
 */
public class ReflectFixture {

    /** Performs the forbidden reflection calls, the violation itself. */
    public void use() throws Exception {
        Class<?> clazz = Class.forName("java.lang.String");
        Method method = clazz.getMethod("length");
        method.setAccessible(true);
        method.invoke("x");
    }
}