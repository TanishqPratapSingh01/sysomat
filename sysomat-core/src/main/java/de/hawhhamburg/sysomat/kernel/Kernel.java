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

import de.hawhhamburg.sysomat.machine.MemoryRangeException;
import de.hawhhamburg.sysomat.machine.PhysicalMemory;
import de.hawhhamburg.sysomat.machine.cpu.Edu32Cpu;
import de.hawhhamburg.sysomat.machine.cpu.InterruptHandler;
import de.hawhhamburg.sysomat.machine.cpu.PageFaultException;
import de.hawhhamburg.sysomat.machine.cpu.Registers;
import de.hawhhamburg.sysomat.machine.cpu.TrapFrame;
import de.hawhhamburg.sysomat.machine.devices.ConsoleDevice;
import de.hawhhamburg.sysomat.machine.mmu.Mmu;
import de.hawhhamburg.sysomat.machine.mmu.Tlb;
import de.hawhhamburg.sysomat.scheduler.Scheduler;
import de.hawhhamburg.sysomat.stats.ProcessTiming;
import de.hawhhamburg.sysomat.stats.ProcessTimingTracker;
import java.util.ArrayList;
import java.util.List;

/**
 * The default operating system of tasks T5.1 and T5.2 (AGENTS.md
 * sections 3.3, 4.3 and 4.6): the Java kernel side that manages the
 * {@link ProcessTable}, performs context switches, dispatches the
 * syscalls, serves the timer and ends faulting processes. It runs
 * outside the simulated CPU and changes the machine only through the
 * same structures guest code uses: the register file ({@code cr3},
 * {@code ksp}), the page directories, the trap frame and the device
 * registers.
 *
 * <p>A context switch ({@link #switchTo}) saves the running process's
 * {@link ProcessContext} from the live register file and loads the
 * target's. When the switch happens inside trap delivery — the normal
 * case for syscalls, the timer and exceptions — the caller passes the
 * {@link TrapFrame}: the live {@code eip}, {@code esp} and
 * {@code eflags} are then the trapping or kernel-side values, so the
 * kernel takes the interrupted user state from the frame, and it
 * redirects the frame so the machine resumes the target process after
 * the implicit {@code iret}. Changing {@code cr3} flushes the TLB,
 * like the reload of the control register on real hardware (AGENTS.md
 * section 4.4). User processes are dispatched with interrupts enabled:
 * the kernel does the {@code sti} that ring-3 code cannot execute
 * (section 4.2), so the timer can wake sleeping processes.</p>
 *
 * <p>The syscalls of AGENTS.md section 4.6 arrive through the handler
 * from {@link #createSyscallHandler()} (vector {@code 0x80}, DPL 3):
 * {@code exit}, {@code write}, {@code yield} and {@code sleep}. The
 * handler from {@link #createTimerHandler()} (vector 32) wakes
 * processes whose sleep count reached zero; the handler from
 * {@link #createFaultHandler()} (vectors 0, 6, 13, 14) ends the
 * current process when it faults from ring 3 — a faulty process
 * terminates itself, the machine keeps running. When no process is
 * ready the CPU waits for an interrupt; when all processes are
 * terminated the machine stops.</p>
 *
 * <p>The kernel also owns the {@link BootInfo} page: it writes the
 * machine shape at construction and records every process's page
 * directory as processes are added. Scheduling decisions come from the
 * injected {@link Scheduler} (task T5.3: the timer period is the
 * round-robin quantum), and the {@link ProcessTimingTracker} records
 * waiting, running and sojourn times in logical time.</p>
 */
public class Kernel {

    /** The software-interrupt vector a user program uses for syscalls. */
    public static final int SYSCALL_VECTOR = 0x80;
    /** Syscall number: {@code exit(code)}. */
    public static final int SYS_EXIT = 1;
    /** Syscall number: {@code write(addr, len)}. */
    public static final int SYS_WRITE = 2;
    /** Syscall number: {@code yield()}. */
    public static final int SYS_YIELD = 3;
    /** Syscall number: {@code sleep(ticks)}. */
    public static final int SYS_SLEEP = 4;
    /**
     * The exception vectors that end a ring-3 process with a visible
     * cause (AGENTS.md section 4.6): #DE, #UD, #GP and #PF.
     */
    public static final int[] FAULT_VECTORS = {0, 6, 13, 14};

    private final Registers registers;
    private final PhysicalMemory memory;
    private final Mmu mmu;
    private final Edu32Cpu cpu;
    private final ConsoleDevice console;
    private final Tlb tlb;
    private final BootInfo bootInfo;
    private final ProcessTable table;
    private final Scheduler scheduler;
    private final ProcessTimingTracker timing = new ProcessTimingTracker();

    /**
     * Creates the kernel, writes the boot-info header and clears the
     * process table.
     *
     * @param registers    the live register file, not {@code null}
     * @param memory       the physical memory, not {@code null}
     * @param mmu          the MMU (address translation for
     *                     {@code write}, TLB for context switches),
     *                     not {@code null}
     * @param cpu          the CPU the kernel stops or lets wait when
     *                     no process is ready, not {@code null}
     * @param console      the console device the {@code write} syscall
     *                     outputs to, not {@code null}
     * @param scheduler    the scheduling policy, not {@code null}
     * @param poolStart    the physical address of the first free frame
     * @param poolSize     the frame pool size in bytes
     * @param swapSlots    the number of swap slots
     * @param maxProcesses the maximum process count, within
     *                   {@link BootInfo#MAX_PROCESS_LIMIT}
     */
    public Kernel(Registers registers, PhysicalMemory memory, Mmu mmu,
            Edu32Cpu cpu, ConsoleDevice console, Scheduler scheduler,
            int poolStart, int poolSize, int swapSlots, int maxProcesses) {
        if (registers == null || memory == null || mmu == null || cpu == null
                || console == null || scheduler == null) {
            throw new IllegalArgumentException(
                    "registers, memory, mmu, cpu, console and scheduler"
                            + " must not be null");
        }
        this.registers = registers;
        this.memory = memory;
        this.mmu = mmu;
        this.cpu = cpu;
        this.console = console;
        this.scheduler = scheduler;
        this.tlb = mmu.getTlb();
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
        timing.submitted(process.getPid(), (int) cpu.getLogicalTime());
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
            captureInto(current, frame);
            current.setState(ProcessState.READY);
            timing.leftRunning(current.getPid(), (int) cpu.getLogicalTime());
        }
        int oldCr3 = registers.getCr3();
        target.getContext().applyTo(registers);
        if (registers.getCr3() != oldCr3) {
            // Like a cr3 reload on real hardware: stale translations
            // of the previous address space must not serve (AGENTS.md
            // section 4.4).
            tlb.flush();
        }
        // User processes run with interrupts enabled; the kernel does
        // the sti that ring-3 code cannot execute (section 4.2), so the
        // timer can wake sleeping processes (section 4.6).
        int resumedEflags = target.getContext().getEflags() | Registers.FLAG_IF;
        registers.setEflags(resumedEflags);
        timing.dispatched(target.getPid(), (int) cpu.getLogicalTime(),
                target.getState() == ProcessState.READY);
        target.setState(ProcessState.RUNNING);
        table.setRunning(target);
        if (frame != null) {
            // Redirect the delivery so the implicit iret resumes the
            // target process with its own stack and flags.
            frame.setEip(target.getContext().getEip());
            frame.setEflags(resumedEflags);
            if (frame.isRingSwitch()) {
                frame.setSavedEsp(target.getContext().getEsp());
            }
        }
    }

    /**
     * Ends a process with a clean exit code of 0.
     *
     * @param process the process to terminate, not {@code null}
     */
    public void terminate(Process process) {
        terminate(process, 0, 0);
    }

    /**
     * Ends a process and records the visible cause: the exit code of an
     * {@code exit} syscall, or the fault vector and error code of an
     * exception that ended it.
     *
     * @param process     the process to terminate, not {@code null}
     * @param exitCode    the exit code
     * @param faultVector the ending vector, 0 for a clean exit
     */
    public void terminate(Process process, int exitCode, int faultVector) {
        if (process == null) {
            throw new IllegalArgumentException("process must not be null");
        }
        if (process.getState() == ProcessState.RUNNING) {
            timing.leftRunning(process.getPid(), (int) cpu.getLogicalTime());
        }
        process.setState(ProcessState.TERMINATED);
        process.setExitCode(exitCode);
        process.setFaultVector(faultVector);
        timing.finished(process.getPid(), (int) cpu.getLogicalTime());
        if (table.getRunning() == process) {
            table.setRunning(null);
        }
    }

    // --- handler factories (registered on the CPU, AGENTS.md 3.3) -----

    /**
     * @return the Java handler for the syscall vector {@code 0x80}
     *         (DPL 3), dispatching {@code exit}, {@code write},
     *         {@code yield} and {@code sleep}
     */
    public InterruptHandler createSyscallHandler() {
        return (vector, frame, regs) -> dispatchSyscall(frame, regs);
    }

    /**
     * @return the Java handler for the timer vector 32: it wakes
     *         processes whose sleep count reached zero
     */
    public InterruptHandler createTimerHandler() {
        return (vector, frame, regs) -> onTimerInterrupt(frame);
    }

    /**
     * @return the Java handler for the fault vectors {0, 6, 13, 14}: a
     *         fault from ring 3 ends the current process with a visible
     *         cause; a fault from ring 0 is a kernel bug
     */
    public InterruptHandler createFaultHandler() {
        return (vector, frame, regs) -> onFault(vector, frame);
    }

    // --- syscall dispatch (AGENTS.md 4.6) ------------------------------

    private void dispatchSyscall(TrapFrame frame, Registers regs) {
        Process current = table.getRunning();
        if (current == null) {
            throw new IllegalStateException("syscall without a running process");
        }
        switch (regs.getEax()) {
            case SYS_EXIT:
                terminate(current, regs.getEbx(), 0);
                dispatchNext(frame);
                break;
            case SYS_WRITE:
                sysWrite(current, regs.getEbx(), regs.getEcx(), frame);
                break;
            case SYS_YIELD:
                sysYield(current, frame);
                break;
            case SYS_SLEEP:
                sysSleep(current, regs.getEbx(), frame);
                break;
            default:
                // An unknown syscall number ends the process with a
                // visible cause, like any other invalid operation.
                terminate(current, 0xFF, SYSCALL_VECTOR);
                dispatchNext(frame);
                break;
        }
    }

    private void sysWrite(Process current, int addr, int len, TrapFrame frame) {
        if (len <= 0) {
            return;
        }
        try {
            int physical = mmu.translateAddress(addr, 3, registers.getCr3(),
                    false);
            for (int i = 0; i < len; i++) {
                console.writeRegister(ConsoleDevice.REG_DATA,
                        memory.readByte(physical + i));
            }
        } catch (PageFaultException | MemoryRangeException e) {
            // The address is not valid user memory: the process ends
            // with a visible cause, like a page fault.
            terminate(current, 0xFF, 14);
            dispatchNext(frame);
        }
    }

    private void sysYield(Process current, TrapFrame frame) {
        Process next = pickNext(current);
        if (next != null && next != current) {
            switchTo(next, frame);
        }
        // Nobody else is ready: the process keeps the CPU.
    }

    private void sysSleep(Process current, int ticks, TrapFrame frame) {
        if (ticks <= 0) {
            return;
        }
        captureInto(current, frame);
        current.setState(ProcessState.BLOCKED);
        current.setSleepTicks(ticks);
        timing.leftRunning(current.getPid(), (int) cpu.getLogicalTime());
        table.setRunning(null);
        dispatchNext(frame);
    }

    // --- timer and faults ----------------------------------------------

    private void onTimerInterrupt(TrapFrame frame) {
        for (Process process : table.getAll()) {
            if (process.getState() == ProcessState.BLOCKED
                    && process.getSleepTicks() > 0) {
                process.setSleepTicks(process.getSleepTicks() - 1);
                if (process.getSleepTicks() == 0) {
                    process.setState(ProcessState.READY);
                    timing.becameReady(process.getPid(), (int) cpu.getLogicalTime());
                }
            }
        }
        Process running = table.getRunning();
        if (running == null) {
            dispatchNext(frame);
            return;
        }
        // Round robin (task T5.3): the timer period is the quantum —
        // every timer interrupt hands the CPU to the next ready
        // process, if there is one. Other policies decide here too;
        // a policy that never preempts simply always returns the
        // running process.
        Process next = pickNext(running);
        if (next != null && next != running) {
            switchTo(next, frame);
        }
    }

    private void onFault(int vector, TrapFrame frame) {
        if (!frame.isRingSwitch()) {
            // A fault in ring 0 is a kernel bug, not a process fault.
            throw new IllegalStateException(
                    "exception " + vector + " in kernel mode");
        }
        Process current = table.getRunning();
        if (current != null) {
            int cause = frame.hasErrorCode() ? frame.getErrorCode() : vector;
            terminate(current, cause, vector);
        }
        dispatchNext(frame);
    }

    // --- dispatch and helpers -------------------------------------------

    /**
     * Picks the next process to run after the current one left the CPU
     * (exit, sleep, fault, unknown syscall): the first ready process,
     * or — when there is none — the machine waits for an interrupt, or
     * stops when every process is terminated (AGENTS.md section 4.6).
     */
    private void dispatchNext(TrapFrame frame) {
        Process next = pickNext(null);
        if (next != null) {
            switchTo(next, frame);
        } else if (allTerminated()) {
            cpu.stop();
        } else {
            cpu.waitForInterrupt();
        }
    }

    /**
     * Asks the scheduler for the next process to run.
     *
     * @param current the process that holds the CPU, or {@code null}
     *            when none runs
     * @return the process to run next, or {@code null} when no process
     *         is ready
     */
    private Process pickNext(Process current) {
        List<Process> ready = new ArrayList<>();
        for (Process process : table.getAll()) {
            if (process.getState() == ProcessState.READY) {
                ready.add(process);
            }
        }
        int[] readyPids = new int[ready.size()];
        for (int i = 0; i < ready.size(); i++) {
            readyPids[i] = ready.get(i).getPid();
        }
        int pid = scheduler.pick(current == null ? -1 : current.getPid(),
                readyPids);
        return pid == -1 ? null : table.getByPid(pid);
    }

    private boolean allTerminated() {
        for (Process process : table.getAll()) {
            if (process.getState() != ProcessState.TERMINATED) {
                return false;
            }
        }
        return true;
    }

    /**
     * Saves a process's interrupted user state from the live register
     * file; during trap delivery the live {@code eip}, {@code esp} and
     * {@code eflags} are the trapping or kernel-side values, so they
     * come from the frame.
     */
    private void captureInto(Process process, TrapFrame frame) {
        process.getContext().captureFrom(registers);
        if (frame != null) {
            process.getContext().setEip(frame.getEip());
            process.getContext().setEflags(frame.getEflags());
            if (frame.isRingSwitch()) {
                process.getContext().setEsp(frame.getSavedEsp());
            }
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

    /** @return the scheduling policy */
    public Scheduler getScheduler() {
        return scheduler;
    }

    /** @return the per-process timing records in logical time */
    public ProcessTimingTracker getTimingTracker() {
        return timing;
    }

    /**
     * Drops all processes and clears the per-process entries of the
     * boot-info page; the header stays. The loader calls this when the
     * machine is rebuilt.
     */
    public void reset() {
        table.reset();
        scheduler.reset();
        timing.reset();
        int max = bootInfo.getMaxProcesses();
        for (int pid = 1; pid <= max; pid++) {
            bootInfo.setCr3(pid, 0);
        }
    }
}