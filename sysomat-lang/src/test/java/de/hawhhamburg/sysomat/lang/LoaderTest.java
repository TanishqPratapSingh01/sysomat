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

import de.hawhhamburg.sysomat.machine.cpu.CpuState;
import de.hawhhamburg.sysomat.machine.cpu.Registers;
import org.junit.jupiter.api.Test;

/**
 * Tests for the loader of task T4.2 (AGENTS.md section 4.4): the initial
 * state is correct, a ring-3 program runs to its {@code int 0x80}, the
 * segment contents arrive in memory unchanged, and the page permissions
 * hold (read-only text, protected kernel and device pages, reachable
 * console, writable data and user stack).
 */
class LoaderTest {

    private static final int RAM = 4 * 1024 * 1024;
    private static final int CONSOLE_MMIO = 0xF0001000;
    private static final int TIMER_MMIO = 0xF0000000;
    private static final int KERNEL_MAP = 0xC0000000;

    private final Assembler assembler = new Assembler();

    private Loader loaderWith(Program program) {
        Loader loader = new Loader(RAM);
        loader.load(program);
        return loader;
    }

    private void runToPark(Loader loader) {
        loader.getCpu().addBreakpoint(loader.getParkVirtual());
        loader.getCpu().run(1000);
    }

    // --- initial state ---

    @Test
    void initialStateIsCorrect() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    nop",
                "    int 0x80"));
        Loader loader = loaderWith(program);

        assertEquals(3, loader.getRegisters().getCpl(), "the program starts in ring 3");
        assertEquals(Loader.STACK_TOP_VA, loader.getRegisters().getEsp());
        assertEquals(loader.getKernelStackTop(), loader.getRegisters().getKsp());
        assertEquals(loader.getPageDirectory(), loader.getRegisters().getCr3());
        assertEquals(loader.getIdtVirtual(), loader.getRegisters().getIdtr());
        assertEquals(program.getEntryAddress(), loader.getRegisters().getEip());
        assertTrue((loader.getRegisters().getCr0() & Registers.CR0_PG) != 0,
                "paging is enabled");
        assertTrue(loader.getKernelStackTop() >= Loader.KERNEL_MAP_VA,
                "the kernel stack lives in the kernel direct map");
    }

    // --- a ring-3 program runs to its syscall ---

    @Test
    void ring3ProgramRunsToSyscall() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, [value]",
                "    add eax, 1",
                "    mov [value], eax",
                "    mov ebx, 0xF0001000",
                "    mov [ebx], eax",
                "    mov eax, 42",
                "    int 0x80",
                "section .data",
                "value:",
                "    dd 64"));
        Loader loader = loaderWith(program);
        runToPark(loader);

        assertEquals(1, loader.getSyscallCount(), "the syscall trapped once");
        assertEquals(42, loader.getLastSyscallNumber(), "eax carried the syscall number");
        assertEquals(loader.getParkVirtual(), loader.getCpu().getRegisters().getEip(),
                "the machine parked after the trap");
        assertEquals("A", loader.getConsole().getOutputText(),
                "ring-3 code wrote the console through MMIO");
    }

    @Test
    void segmentContentsReachMemory() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    nop",
                "    int 0x80",
                "section .data",
                "value:",
                "    dd 0xDEADBEEF"));
        Loader loader = loaderWith(program);

        int valueVa = program.getSymbols().get("value");
        int physical = loader.getMmu().translateAddress(valueVa, 3,
                loader.getPageDirectory(), false);
        assertEquals(0xDEADBEEF, loader.getMemory().readWord(physical),
                "the data segment was copied verbatim");
    }

    // --- page permissions ---

    @Test
    void textIsReadOnlyFromRing3() throws Exception {
        Loader loader = loaderWith(assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 5",
                "    mov [0x400000], eax",
                "    int 0x80")));
        loader.getCpu().run(100);
        assertEquals(CpuState.CRASHED, loader.getCpu().getState(),
                "a write to read-only text faults");
        assertEquals(Loader.TEXT_VA, loader.getRegisters().getCr2());
    }

    @Test
    void kernelPageIsProtectedFromRing3() throws Exception {
        Loader loader = loaderWith(assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, [0xC0000000]",
                "    int 0x80")));
        loader.getCpu().run(100);
        assertEquals(CpuState.CRASHED, loader.getCpu().getState(),
                "a ring-3 read of a kernel page faults");
        assertEquals(KERNEL_MAP, loader.getRegisters().getCr2());
    }

    @Test
    void timerIsNotReachableFromRing3() throws Exception {
        Loader loader = loaderWith(assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, [0xF0000000]",
                "    int 0x80")));
        loader.getCpu().run(100);
        assertEquals(CpuState.CRASHED, loader.getCpu().getState(),
                "the timer MMIO page is kernel-only");
        assertEquals(TIMER_MMIO, loader.getRegisters().getCr2());
    }

    @Test
    void dataSegmentIsWritableFromRing3() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 99",
                "    mov [value], eax",
                "    int 0x80",
                "section .data",
                "value:",
                "    dd 0"));
        Loader loader = loaderWith(program);
        runToPark(loader);

        int valueVa = program.getSymbols().get("value");
        int physical = loader.getMmu().translateAddress(valueVa, 3,
                loader.getPageDirectory(), false);
        assertEquals(99, loader.getMemory().readWord(physical),
                "the writable data page accepted the store");
    }

    @Test
    void stackPagesAreMappedUserWritable() throws Exception {
        Loader loader = loaderWith(assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 0x11111111",
                "    push eax",
                "    pop ebx",
                "    mov eax, 3",
                "    int 0x80")));
        runToPark(loader);
        assertEquals(0x11111111, loader.getRegisters().getEbx(),
                "the user stack works from ring 3");
        assertEquals(3, loader.getLastSyscallNumber());
    }

    @Test
    void binaryImageLoads() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, 7",
                "    int 0x80"));
        byte[] image = BinaryFormat.write(program);
        Loader loader = new Loader(RAM);
        loader.loadBinary(image);
        runToPark(loader);
        assertEquals(1, loader.getSyscallCount());
        assertEquals(7, loader.getLastSyscallNumber());
    }
}