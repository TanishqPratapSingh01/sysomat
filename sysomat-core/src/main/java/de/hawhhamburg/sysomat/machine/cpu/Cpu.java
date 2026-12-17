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
 * The contract every simulated processor fulfils, whatever its profile.
 * EDU32 (see AGENTS.md section 4) is the first implementation; a faithful
 * 80386 profile may follow as a second implementation without changes to
 * the rest of the system.
 */
public interface Cpu {

    /**
     * The register file of this CPU. The object is mutable and reflects
     * the live state; the UI and the kernel read it, the instruction
     * interpreter writes it.
     *
     * @return the register file, never {@code null}
     */
    Registers getRegisters();

    /**
     * The current execution state.
     *
     * @return the state, never {@code null}
     */
    CpuState getState();

    /**
     * Executes exactly one instruction at {@code eip}. Instruction fetch
     * does not emit events; every state change of the instruction is
     * reported to the registered {@link CpuListener}s with old and new
     * values.
     *
     * <p>Faults propagate as typed {@link CpuFaultException}s and leave
     * the machine unchanged (precise exceptions, AGENTS.md section 4.3);
     * {@code eip} still points at the faulting instruction.</p>
     */
    void step();

    /**
     * Resets the CPU to its power-on state: all registers zero, CPL 0,
     * state {@link CpuState#RUNNING}. Memory is not touched here.
     */
    void reset();

    /**
     * Registers an event listener. The same instance may only be
     * registered once.
     *
     * @param listener the listener to add
     * @throws IllegalArgumentException if already registered
     */
    void addCpuListener(CpuListener listener);

    /**
     * Removes a previously registered event listener.
     *
     * @param listener the listener to remove
     * @throws IllegalArgumentException if not registered
     */
    void removeCpuListener(CpuListener listener);
}