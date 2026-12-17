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
package de.hawhhamburg.sysomat.machine.cpu;

/**
 * The EDU32 CPU: an 80386-inspired profile with fixed-length instructions
 * and no segmenting (AGENTS.md section 4). This first version carries the
 * register file and the execution state; instruction decoding and the
 * execution loop are added by tasks T1.3 to T1.5.
 */
public class Edu32Cpu implements Cpu {

    private final Registers registers = new Registers();
    private CpuState state = CpuState.RUNNING;

    @Override
    public Registers getRegisters() {
        return registers;
    }

    @Override
    public CpuState getState() {
        return state;
    }

    @Override
    public void reset() {
        registers.reset();
        state = CpuState.RUNNING;
    }
}