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
package pub.source.sysomat.lang.sysc;

import java.util.List;

/**
 * A complete SysC compilation unit: the global declarations and the
 * functions of one source file, as produced by {@link SyscParser}.
 */
public final class SyscUnit {

    private final List<SyscGlobal> globals;
    private final List<SyscFunction> functions;

    /**
     * Creates a compilation unit from its parts.
     *
     * @param globals   the global variable declarations, may be empty
     * @param functions the function declarations, may be empty
     */
    public SyscUnit(List<SyscGlobal> globals, List<SyscFunction> functions) {
        this.globals = globals;
        this.functions = functions;
    }

    /**
     * The global variable declarations of the unit.
     *
     * @return the globals in declaration order, never {@code null}
     */
    public List<SyscGlobal> getGlobals() {
        return globals;
    }

    /**
     * The function declarations of the unit.
     *
     * @return the functions in declaration order, never {@code null}
     */
    public List<SyscFunction> getFunctions() {
        return functions;
    }
}
