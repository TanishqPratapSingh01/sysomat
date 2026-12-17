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
package de.hawhhamburg.sysomat.lang.sysc;

import java.util.List;

/**
 * A complete SysC compilation unit: the global declarations and the
 * functions of one source file, as produced by {@link SyscParser}.
 */
public final class SyscUnit {

    private final List<SyscGlobal> globals;
    private final List<SyscFunction> functions;

    public SyscUnit(List<SyscGlobal> globals, List<SyscFunction> functions) {
        this.globals = globals;
        this.functions = functions;
    }

    public List<SyscGlobal> getGlobals() {
        return globals;
    }

    public List<SyscFunction> getFunctions() {
        return functions;
    }
}