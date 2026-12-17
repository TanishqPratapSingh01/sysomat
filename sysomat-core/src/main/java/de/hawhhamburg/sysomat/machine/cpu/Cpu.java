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
     * state {@link CpuState#RUNNING}, logical time zero. Memory and
     * breakpoints are not touched here.
     */
    void reset();

    /**
     * Executes instructions until {@code maxInstructions} have run, the
     * CPU leaves {@link CpuState#RUNNING} (for example {@code hlt} moves
     * it to waiting or stopped), or {@code eip} reaches a breakpoint
     * (checked before the instruction executes). Faults propagate as
     * typed {@link CpuFaultException}s and leave the machine unchanged.
     *
     * <p>This never blocks and never uses a thread of its own: the
     * caller decides how often and when to call it (AGENTS.md task
     * T1.5). A CPU that is not running makes no progress and returns
     * {@code 0}.</p>
     *
     * @param maxInstructions the maximum number of instructions to
     *            execute, not negative
     * @return the number of instructions executed in this call
     * @throws IllegalArgumentException if {@code maxInstructions} is
     *             negative
     */
    int run(int maxInstructions);

    /**
     * The logical time of this CPU in instruction ticks and idle cycles,
     * never wall-clock time (AGENTS.md section 4.7). Every executed
     * instruction advances it by one; {@link #idle()} adds idle cycles.
     *
     * @return the logical time, zero after {@link #reset()}
     */
    long getLogicalTime();

    /**
     * Advances the logical time by one idle cycle. The caller uses this
     * when the machine has no work to do, for example while the CPU
     * waits for an interrupt that has not arrived yet.
     */
    void idle();

    /**
     * Adds a breakpoint: {@link #run(int)} stops before executing the
     * instruction at {@code address}. Adding the same address twice has
     * no further effect. {@link #step()} ignores breakpoints.
     *
     * @param address the instruction address
     */
    void addBreakpoint(int address);

    /**
     * Removes a breakpoint.
     *
     * @param address the instruction address
     * @throws IllegalArgumentException if no breakpoint is set there
     */
    void removeBreakpoint(int address);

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