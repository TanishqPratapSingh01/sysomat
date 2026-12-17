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
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.hawhhamburg.sysomat.kernel.Process;
import de.hawhhamburg.sysomat.kernel.ProcessState;
import de.hawhhamburg.sysomat.machine.cpu.CpuState;
import de.hawhhamburg.sysomat.stats.ProcessTiming;
import org.junit.jupiter.api.Test;

/**
 * Integration test for the round-robin scheduler of task T5.3
 * (AGENTS.md task T5.3 acceptance): three processes with the timer as
 * the quantum produce the expected order — each writes one character
 * per turn, in PID order — and the waiting, running and sojourn times
 * add up in logical time.
 */
class SchedulerTest {

    private static final int RAM = 4 * 1024 * 1024;

    private final Assembler assembler = new Assembler();

    /** A program that writes one character and exits. */
    private Program charProgram(int character) throws AssemblerException {
        String text = String.format(
                "section .text\n"
                + "start:\n"
                + "    mov eax, 2\n"
                + "    mov ebx, msg\n"
                + "    mov ecx, 1\n"
                + "    int 0x80\n"
                + "    mov eax, 1\n"
                + "    xor ebx, ebx\n"
                + "    int 0x80\n"
                + "section .data\n"
                + "msg:\n"
                + "    db %d",
                character);
        return assembler.assemble(text);
    }

    @Test
    void threeProcessesRunRoundRobinAndTheTimesAddUp() throws Exception {
        Loader loader = new Loader(RAM);
        Process a = loader.load(charProgram(65));       // "A"
        Process b = loader.createProcess(charProgram(66)); // "B"
        Process c = loader.createProcess(charProgram(67)); // "C"
        // The timer period is the quantum (task T5.3): every timer
        // interrupt hands the CPU to the next ready process.
        loader.getTimer().setReload(1);
        loader.getTimer().setEnabled(true);

        for (int i = 0; i < 500; i++) {
            CpuState state = loader.getCpu().getState();
            if (state == CpuState.STOPPED || state == CpuState.CRASHED) {
                break;
            }
            if (loader.getCpu().run(1) == 0) {
                loader.getCpu().idle();
            }
        }

        assertEquals(CpuState.STOPPED, loader.getCpu().getState());
        assertEquals("ABC", loader.getConsole().getOutputText(),
                "each process writes one character per turn, in PID order");
        assertEquals(ProcessState.TERMINATED, a.getState());
        assertEquals(ProcessState.TERMINATED, b.getState());
        assertEquals(ProcessState.TERMINATED, c.getState());

        ProcessTiming ta = loader.getKernel().getTimingTracker().get(1);
        ProcessTiming tb = loader.getKernel().getTimingTracker().get(2);
        ProcessTiming tc = loader.getKernel().getTimingTracker().get(3);

        // A started first, so its turns all come first: A ends before
        // B and C. The end order of B and C depends on where the
        // preemptions land and is not part of the round-robin promise.
        assertTrue(ta.getFinishedAt() < tb.getFinishedAt(),
                "A ends before B");
        assertTrue(ta.getFinishedAt() < tc.getFinishedAt(),
                "A ends before C");

        // Every logical-time tick belongs to exactly one state, so
        // the turnaround adds up: run + wait + blocked. Nobody
        // blocked here. Each instruction plus its dispatch and the
        // preemption delivery around it account for the run time.
        assertEquals(ta.getRunTicks() + ta.getWaitTicks()
                + ta.getBlockedTicks(), ta.getTurnaroundTime(),
                "A's turnaround adds up");
        assertEquals(tb.getRunTicks() + tb.getWaitTicks()
                + tb.getBlockedTicks(), tb.getTurnaroundTime(),
                "B's turnaround adds up");
        assertEquals(tc.getRunTicks() + tc.getWaitTicks()
                + tc.getBlockedTicks(), tc.getTurnaroundTime(),
                "C's turnaround adds up");
        assertEquals(0, ta.getBlockedTicks());
        assertTrue(ta.getRunTicks() > 0 && tb.getRunTicks() > 0
                && tc.getRunTicks() > 0, "every process ran");

        // the later a process starts, the longer it waits; B and C
        // share the same quantum pattern and end with equal waits
        assertTrue(ta.getWaitTicks() < tb.getWaitTicks(),
                "A waits less than B: A=" + ta.getWaitTicks()
                        + " B=" + tb.getWaitTicks() + " C=" + tc.getWaitTicks());
        assertTrue(tb.getWaitTicks() <= tc.getWaitTicks(),
                "B does not wait more than C: A=" + ta.getWaitTicks()
                        + " B=" + tb.getWaitTicks() + " C=" + tc.getWaitTicks());
    }
}