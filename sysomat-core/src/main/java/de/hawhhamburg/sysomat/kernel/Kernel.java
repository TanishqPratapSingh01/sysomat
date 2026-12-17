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
package de.hawhhamburg.sysomat.kernel;

import de.hawhhamburg.sysomat.machine.PhysicalMemory;
import de.hawhhamburg.sysomat.machine.cpu.Registers;
import de.hawhhamburg.sysomat.machine.cpu.TrapFrame;
import de.hawhhamburg.sysomat.machine.mmu.Tlb;

/**
 * The default operating system of task T5.1 (AGENTS.md section 3.3):
 * the Java kernel side that manages the {@link ProcessTable} and
 * performs context switches. It runs outside the simulated CPU and
 * changes the machine only through the same structures guest code
 * uses: the register file ({@code cr3}, {@code ksp}), the page
 * directories and the trap frame.
 *
 * <p>A context switch ({@link #switchTo}) saves the running process's
 * {@link ProcessContext} from the live register file and loads the
 * target's. When the switch happens inside trap delivery — the normal
 * case for syscalls, the timer and exceptions — the caller passes the
 * {@link TrapFrame}: the live {@code esp} and {@code eflags} are then
 * the kernel-side values of the delivery, so the kernel takes the
 * interrupted user state from the frame, and it redirects the frame so
 * the machine resumes the target process after the implicit
 * {@code iret}. Changing {@code cr3} flushes the TLB, like the reload
 * of the control register on real hardware (AGENTS.md section 4.4).</p>
 *
 * <p>The kernel also owns the {@link BootInfo} page: it writes the
 * machine shape at construction and records every process's page
 * directory as processes are added.</p>
 */
public class Kernel {

    private final Registers registers;
    private final Tlb tlb;
    private final BootInfo bootInfo;
    private final ProcessTable table;

    /**
     * Creates the kernel, writes the boot-info header and clears the
     * process table.
     *
     * @param registers   the live register file, not {@code null}
     * @param memory      the physical memory, not {@code null}
     * @param tlb         the TLB to flush on page-directory changes,
     *                    not {@code null}
     * @param poolStart   the physical address of the first free frame
     * @param poolSize    the frame pool size in bytes
     * @param swapSlots   the number of swap slots
     * @param maxProcesses the maximum process count, within
     *                    {@link BootInfo#MAX_PROCESS_LIMIT}
     */
    public Kernel(Registers registers, PhysicalMemory memory, Tlb tlb,
            int poolStart, int poolSize, int swapSlots, int maxProcesses) {
        if (registers == null || memory == null || tlb == null) {
            throw new IllegalArgumentException(
                    "registers, memory and tlb must not be null");
        }
        this.registers = registers;
        this.tlb = tlb;
        this.bootInfo = new BootInfo(memory);
        this.bootInfo.writeHeader(poolStart, poolSize, swapSlots, maxProcesses);
        this.table = new ProcessTable(maxProcesses);
    }

    /**
     * Adds a process to the table and records its page directory in the
     * boot-info page.
     *
     * @param context the initial context, not {@code null}
     * @return the new process in state {@link ProcessState#READY}
     * @throws IllegalStateException when the table is full
     */
    public Process addProcess(ProcessContext context) {
        Process process = table.add(context);
        bootInfo.setCr3(process.getPid(), context.getCr3());
        return process;
    }

    /**
     * Switches to the target process without a trap in flight: the live
     * register file is captured as-is. Used for the first dispatch and
     * for scheduler-driven switches between steps.
     *
     * @param target the process to run next, not {@code null}
     */
    public void switchTo(Process target) {
        switchTo(target, null);
    }

    /**
     * Switches to the target process. With a {@code frame}, the switch
     * happens inside trap delivery: the outgoing process's interrupted
     * user state is taken from the frame (the live {@code eip},
     * {@code esp} and {@code eflags} are the trapping or kernel-side
     * values), and the frame is redirected so the machine resumes the
     * target after the implicit {@code iret}.
     *
     * @param target the process to run next, not {@code null} and not
     *               terminated
     * @param frame  the trap frame of the delivery, or {@code null}
     *               when no trap is in flight
     * @throws IllegalStateException when the target is terminated
     */
    public void switchTo(Process target, TrapFrame frame) {
        if (target == null) {
            throw new IllegalArgumentException("target must not be null");
        }
        if (target.getState() == ProcessState.TERMINATED) {
            throw new IllegalStateException(
                    "cannot switch to terminated process " + target.getPid());
        }
        Process current = table.getRunning();
        if (current != null && current != target
                && current.getState() != ProcessState.TERMINATED) {
            current.getContext().captureFrom(registers);
            if (frame != null) {
                // During trap delivery the live esp/eflags are the
                // kernel-side values and the live eip is the trapping
                // instruction itself; the interrupted user state sits
                // in the frame.
                current.getContext().setEip(frame.getEip());
                current.getContext().setEflags(frame.getEflags());
                if (frame.isRingSwitch()) {
                    current.getContext().setEsp(frame.getSavedEsp());
                }
            }
            current.setState(ProcessState.READY);
        }
        int oldCr3 = registers.getCr3();
        target.getContext().applyTo(registers);
        if (registers.getCr3() != oldCr3) {
            // Like a cr3 reload on real hardware: stale translations
            // of the previous address space must not serve (AGENTS.md
            // section 4.4).
            tlb.flush();
        }
        target.setState(ProcessState.RUNNING);
        table.setRunning(target);
        if (frame != null) {
            // Redirect the delivery so the implicit iret resumes the
            // target process with its own stack and flags.
            frame.setEip(target.getContext().getEip());
            frame.setEflags(target.getContext().getEflags());
            if (frame.isRingSwitch()) {
                frame.setSavedEsp(target.getContext().getEsp());
            }
        }
    }

    /**
     * Ends a process. When the running process terminates, no process
     * is running afterwards; the scheduler (task T5.3) picks the next
     * one.
     *
     * @param process the process to terminate, not {@code null}
     */
    public void terminate(Process process) {
        if (process == null) {
            throw new IllegalArgumentException("process must not be null");
        }
        process.setState(ProcessState.TERMINATED);
        if (table.getRunning() == process) {
            table.setRunning(null);
        }
    }

    /** @return the process currently on the CPU, or {@code null} */
    public Process getRunning() {
        return table.getRunning();
    }

    /** @return the process table */
    public ProcessTable getTable() {
        return table;
    }

    /** @return the boot-info page */
    public BootInfo getBootInfo() {
        return bootInfo;
    }

    /**
     * Drops all processes and clears the per-process entries of the
     * boot-info page; the header stays. The loader calls this when the
     * machine is rebuilt.
     */
    public void reset() {
        table.reset();
        int max = bootInfo.getMaxProcesses();
        for (int pid = 1; pid <= max; pid++) {
            bootInfo.setCr3(pid, 0);
        }
    }
}