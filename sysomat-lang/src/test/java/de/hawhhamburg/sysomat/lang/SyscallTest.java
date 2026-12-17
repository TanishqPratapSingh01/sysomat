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
package de.hawhhamburg.sysomat.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.hawhhamburg.sysomat.kernel.Kernel;
import de.hawhhamburg.sysomat.kernel.Process;
import de.hawhhamburg.sysomat.kernel.ProcessState;
import de.hawhhamburg.sysomat.machine.cpu.CpuState;
import de.hawhhamburg.sysomat.stats.ProcessTiming;
import org.junit.jupiter.api.Test;

/**
 * Tests for the syscalls of task T5.2 (AGENTS.md section 4.6):
 * {@code exit} with its code, {@code write} to the console and with an
 * invalid address, {@code yield} ordering between two processes,
 * {@code sleep} blocking until the timer wakes it, and the rule that a
 * faulting process ends itself while the machine keeps running.
 */
class SyscallTest {

    private static final int RAM = 4 * 1024 * 1024;

    private final Assembler assembler = new Assembler();

    /**
     * Runs while the CPU is executing (delivery steps included),
     * idling only when it waits for an interrupt; idle cycles keep the
     * timer running so sleeping processes can wake (AGENTS.md section
     * 4.7: logical time, never wall-clock time).
     */
    private void runWhileRunning(Loader loader, int maxSteps) {
        for (int i = 0; i < maxSteps; i++) {
            if (loader.getCpu().getState() != CpuState.RUNNING) {
                return;
            }
            if (loader.getCpu().run(1) == 0) {
                loader.getCpu().idle();
            }
        }
    }

    /** Runs until the machine stops or crashes, idling when waiting. */
    private void runToQuiescence(Loader loader, int maxSteps) {
        for (int i = 0; i < maxSteps; i++) {
            CpuState state = loader.getCpu().getState();
            if (state == CpuState.STOPPED || state == CpuState.CRASHED) {
                return;
            }
            if (loader.getCpu().run(1) == 0) {
                loader.getCpu().idle();
            }
        }
    }

    // --- exit and write ---

    @Test
    void exitCarriesTheCode() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 1",
                "    mov ebx, 7",
                "    int 0x80"));
        Loader loader = new Loader(RAM);
        loader.load(program);
        Process first = loader.getKernel().getRunning();
        runToQuiescence(loader, 200);

        assertEquals(ProcessState.TERMINATED, first.getState());
        assertEquals(7, first.getExitCode());
        assertEquals(0, first.getFaultVector());
        assertEquals(CpuState.STOPPED, loader.getCpu().getState());
    }

    @Test
    void writeOutputsToTheConsole() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 2",
                "    mov ebx, msg",
                "    mov ecx, 3",
                "    int 0x80",
                "    mov eax, 1",
                "    xor ebx, ebx",
                "    int 0x80",
                "section .data",
                "msg:",
                "    db 72, 73, 33"));   // "HI!"
        Loader loader = new Loader(RAM);
        loader.load(program);
        runToQuiescence(loader, 200);

        assertEquals("HI!", loader.getConsole().getOutputText());
    }

    @Test
    void writeToAnInvalidAddressEndsTheProcess() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 2",
                "    mov ebx, 0x00800000",   // unmapped
                "    mov ecx, 1",
                "    int 0x80",
                "    mov eax, 1",
                "    xor ebx, ebx",
                "    int 0x80"));
        Loader loader = new Loader(RAM);
        loader.load(program);
        Process first = loader.getKernel().getRunning();
        runToQuiescence(loader, 200);

        assertEquals(ProcessState.TERMINATED, first.getState());
        assertEquals(0xFF, first.getExitCode());
        assertEquals(14, first.getFaultVector(),
                "an invalid write address ends like a page fault");
        assertEquals(CpuState.STOPPED, loader.getCpu().getState());
    }

    // --- yield ---

    @Test
    void yieldHandsTheCpuToTheNextReadyProcess() throws Exception {
        Program a = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 2",       // write \"A\"
                "    mov ebx, msgA",
                "    mov ecx, 1",
                "    int 0x80",
                "    mov eax, 3",       // yield
                "    int 0x80",
                "    mov eax, 2",       // write \"C\"
                "    mov ebx, msgC",
                "    mov ecx, 1",
                "    int 0x80",
                "    mov eax, 1",       // exit
                "    xor ebx, ebx",
                "    int 0x80",
                "section .data",
                "msgA:",
                "    db 65",
                "msgC:",
                "    db 67"));
        Program b = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 2",       // write \"B\"
                "    mov ebx, msgB",
                "    mov ecx, 1",
                "    int 0x80",
                "    mov eax, 1",       // exit
                "    xor ebx, ebx",
                "    int 0x80",
                "section .data",
                "msgB:",
                "    db 66"));
        Loader loader = new Loader(RAM);
        Process first = loader.load(a);
        Process second = loader.createProcess(b);
        runToQuiescence(loader, 200);

        assertEquals("ABC", loader.getConsole().getOutputText(),
                "A yields after its first write, B exits, A finishes");
        assertEquals(ProcessState.TERMINATED, first.getState());
        assertEquals(ProcessState.TERMINATED, second.getState());
        assertEquals(CpuState.STOPPED, loader.getCpu().getState());
    }

    // --- sleep ---

    @Test
    void sleepBlocksUntilTheTimerWakesTheProcess() throws Exception {
        Program sleeper = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 4",       // sleep(5)
                "    mov ebx, 5",
                "    int 0x80",
                "    mov eax, 1",       // exit after waking
                "    xor ebx, ebx",
                "    int 0x80"));
        Program quick = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 1",       // exit right away
                "    xor ebx, ebx",
                "    int 0x80"));
        Loader loader = new Loader(RAM);
        Process a = loader.load(sleeper);
        Process b = loader.createProcess(quick);
        loader.getTimer().setReload(1);
        loader.getTimer().setEnabled(true);

        // A sleeps, the kernel dispatches B, B ends: the machine waits
        // for the timer, and A is still blocked.
        runWhileRunning(loader, 100);
        assertEquals(ProcessState.BLOCKED, a.getState(),
                "sleep blocks the process");
        assertTrue(a.getSleepTicks() > 0, "the sleep count is still running");
        assertEquals(ProcessState.TERMINATED, b.getState());
        assertEquals(CpuState.WAITING, loader.getCpu().getState(),
                "the CPU waits for the timer");

        // The timer wakes A, which finishes; the machine stops.
        runToQuiescence(loader, 200);
        assertEquals(ProcessState.TERMINATED, a.getState());
        assertEquals(0, a.getExitCode());
        assertEquals(CpuState.STOPPED, loader.getCpu().getState());
        assertNotEquals(b.getContext().getCr3(), a.getContext().getCr3());

        // the sleep period counts as blocked time, and the turnaround
        // still adds up (task T5.3 timing)
        ProcessTiming ta = loader.getKernel().getTimingTracker().get(1);
        assertTrue(ta.getBlockedTicks() > 0, "the sleep period is blocked time");
        assertEquals(ta.getRunTicks() + ta.getWaitTicks()
                + ta.getBlockedTicks(), ta.getTurnaroundTime(),
                "A's turnaround adds up");
    }

    // --- faults end one process, not the machine ---

    @Test
    void aFaultingProcessEndsItselfWhileTheOtherRuns() throws Exception {
        Program faulty = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 1",
                "    xor edx, edx",
                "    xor ebx, ebx",
                "    div ebx",          // #DE: division by zero
                "    mov eax, 1",
                "    xor ebx, ebx",
                "    int 0x80"));
        Program healthy = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 2",       // write \"!\"
                "    mov ebx, msg",
                "    mov ecx, 1",
                "    int 0x80",
                "    mov eax, 1",
                "    xor ebx, ebx",
                "    int 0x80",
                "section .data",
                "msg:",
                "    db 33"));
        Loader loader = new Loader(RAM);
        Process first = loader.load(faulty);
        Process second = loader.createProcess(healthy);
        runToQuiescence(loader, 200);

        assertEquals(ProcessState.TERMINATED, first.getState());
        assertEquals(0, first.getFaultVector(), "#DE is vector 0");
        assertEquals(ProcessState.TERMINATED, second.getState(),
                "the healthy process kept running");
        assertEquals(0, second.getExitCode());
        assertEquals("!", loader.getConsole().getOutputText());
        assertEquals(CpuState.STOPPED, loader.getCpu().getState(),
                "the machine survived the fault and stopped cleanly");
    }

    @Test
    void handlerFactoriesAndConstantsAreSane() {
        assertEquals(0x80, Kernel.SYSCALL_VECTOR);
        assertEquals(1, Kernel.SYS_EXIT);
        assertEquals(2, Kernel.SYS_WRITE);
        assertEquals(3, Kernel.SYS_YIELD);
        assertEquals(4, Kernel.SYS_SLEEP);
        assertEquals(4, Kernel.FAULT_VECTORS.length);
    }
}