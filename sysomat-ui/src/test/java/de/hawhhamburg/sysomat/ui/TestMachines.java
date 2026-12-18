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

import de.hawhhamburg.sysomat.lang.Assembler;
import de.hawhhamburg.sysomat.lang.AssemblerException;
import de.hawhhamburg.sysomat.lang.Loader;

/**
 * Builds the small machine the T7.2 view-model tests run against. The
 * sample fills {@code .text} with six instructions and {@code .data}
 * with one dword, so the register, hexdump, disassembly and stack
 * views all have meaningful content after a load.
 */
final class TestMachines {

    /** The sample program source; the application default itself. */
    static final String SAMPLE = AppModel.SAMPLE_SOURCE;

    /** Virtual address of the {@code total} dword in {@code .data}. */
    static final int TOTAL_VA = 0x401000;

    private TestMachines() {
    }

    /**
     * @return a light 1 MiB machine with {@link #SAMPLE} loaded, ready
     *         to run at the entry point
     */
    static Loader sampleLoader() {
        return loader(SAMPLE);
    }

    /**
     * @param source the assembly source to load
     * @return a light 1 MiB machine with that program at its entry point
     */
    static Loader loader(String source) {
        Loader loader = new Loader(1024 * 1024);
        try {
            loader.load(new Assembler().assemble(source));
        } catch (AssemblerException e) {
            throw new ExceptionInInitializerError(e);
        }
        return loader;
    }
}