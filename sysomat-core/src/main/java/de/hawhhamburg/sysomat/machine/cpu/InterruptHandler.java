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
 * A Java-side handler for an exception, interrupt or software
 * interrupt, registered with
 * {@link Cpu#registerInterruptHandler(int, int, InterruptHandler)}.
 *
 * <p>Dispatch follows AGENTS.md section 3.3: when the IDT entry of the
 * vector is present the guest handler runs, otherwise this Java
 * handler, otherwise the delivery fails. The machine builds the same
 * trap frame for both kinds of handler.</p>
 *
 * <p>The handler runs synchronously outside the simulated instruction
 * stream. When it returns, the machine restores the interrupted context
 * from the (possibly edited) frame, exactly like an implicit
 * {@code iret}: {@code eip} and {@code eflags} always, and on a ring
 * switch the saved stack pointer as well. The handler can therefore
 * redirect the resumption, change flags or, for a syscall-like vector,
 * adjust {@code registers} directly.</p>
 */
@FunctionalInterface
public interface InterruptHandler {

    /**
     * Handles one delivery.
     *
     * @param vector the delivered vector
     * @param frame the trap frame; editable, see {@link TrapFrame}
     * @param registers the live register file, for syscalls and handlers
     *            that need the user state
     */
    void handle(int vector, TrapFrame frame, Registers registers);
}