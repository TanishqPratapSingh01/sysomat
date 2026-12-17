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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.hawhhamburg.sysomat.kernel.BootInfo;
import de.hawhhamburg.sysomat.kernel.PageFaultHandler;
import de.hawhhamburg.sysomat.kernel.Process;
import de.hawhhamburg.sysomat.kernel.ProcessState;
import de.hawhhamburg.sysomat.machine.cpu.CpuState;
import de.hawhhamburg.sysomat.machine.mmu.Mmu;
import org.junit.jupiter.api.Test;

/**
 * Tests for the frame-pool loader mode of task T6.6 (AGENTS.md
 * sections 3.3 and 4.4): writable segments start in the swap, the Java
 * page-fault handler serves their faults through the pool, the pool is
 * small enough to force evictions, and the boot-info page reports the
 * pool's geometry. A program whose data spans three pages in a
 * two-frame pool exercises load, evict (with swap-out of the dirty
 * page) and reload, and its output proves the data survived.
 */
class LoaderFramePoolTest {

    private static final int RAM = 2 * 1024 * 1024;
    private static final int POOL_BYTES = 2 * Mmu.PAGE_SIZE;
    /** The data section starts one page after the single-page text. */
    private static final int DATA_VA = 0x401000;

    private final Assembler assembler = new Assembler();

    private Loader poolLoader(Program program) {
        Loader loader = new Loader(RAM, 1024,
                BootInfo.DEFAULT_MAX_PROCESSES, POOL_BYTES);
        loader.load(program);
        return loader;
    }

    @Test
    void poolGeometryReachesTheBootInfoPage() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    int 0x80"));
        Loader loader = poolLoader(program);

        assertNotNull(loader.getPageFaultHandler(),
                "the pool mode builds the Java fault handler");
        assertNotNull(loader.getFramePool());
        assertEquals(2, loader.getFramePool().getCapacity());
        assertEquals(RAM - POOL_BYTES,
                loader.getKernel().getBootInfo().getPoolStart(),
                "the pool sits at the end of the RAM");
        assertEquals(POOL_BYTES,
                loader.getKernel().getBootInfo().getPoolSize());
        assertTrue(loader.getUpcallScratchFrame() >= Mmu.PAGE_SIZE,
                "the upcall scratch page has a frame of its own");
        assertEquals(0, loader.getUpcallScratchFrame() & 0xFFF,
                "the scratch frame is page aligned");
    }

    @Test
    void withoutAPoolThereIsNoHandler() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    int 0x80"));
        Loader loader = new Loader(RAM);
        loader.load(program);

        assertNull(loader.getPageFaultHandler());
        assertNull(loader.getFramePool());
    }

    @Test
    void writableSegmentStartsSwappedAndCodeIsPinned() throws Exception {
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, [counter]",
                "    int 0x80",
                "section .data",
                "counter:",
                "    dd 7"));
        Loader loader = poolLoader(program);
        Process first = loader.getKernel().getRunning();
        PageFaultHandler handler = loader.getPageFaultHandler();

        // The code and stack pages are registered as pinned and loaded.
        assertTrue(handler.getFrameOf(0x400) >= 0,
                "the code page is pinned and loaded");
        assertTrue(handler.isLoaded(0xBFFFE),
                "the stack pages are pinned and loaded");

        // The data leaf carries the swapped bit and the slot.
        int cr3 = first.getContext().getCr3();
        int directory = loader.getMemory().readWord(
                cr3 + ((DATA_VA >>> 22) & 0x3FF) * 4);
        assertTrue((directory & Mmu.ENTRY_PRESENT) != 0,
                "the data directory entry exists");
        int leaf = loader.getMemory().readWord(
                (directory & Mmu.FRAME_MASK)
                        + ((DATA_VA >>> 12) & 0x3FF) * 4);
        assertEquals(0, leaf & Mmu.ENTRY_PRESENT,
                "the data page starts not present");
        assertTrue((leaf & Mmu.ENTRY_SWAPPED) != 0,
                "the data leaf carries the swapped bit");
        assertEquals(0, (leaf >>> 12) & 0xFFFFF,
                "the first data page owns swap slot 0");
        assertTrue(handler.getFrameOf(DATA_VA >>> 12) < 0,
                "the data page is in the swap");
    }

    @Test
    void aSmallPoolForcesEvictionAndReloadWithoutLosingData()
            throws Exception {
        // Three data pages in a two-frame pool: the third touch evicts
        // the first (dirty, so it goes to the swap), the fourth reloads
        // it. The program only prints "O" when the reloaded value is
        // the one it wrote before the eviction.
        Program program = assembler.assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, [p1]",
                "    add eax, 1",
                "    mov [p1], eax",      // fault 1
                "    mov eax, [p2]",
                "    add eax, 2",
                "    mov [p2], eax",      // fault 2
                "    mov eax, [p3]",
                "    add eax, 3",
                "    mov [p3], eax",      // fault 3, evicts p1
                "    mov eax, [p1]",      // fault 4, reloads p1
                "    cmp eax, 11",
                "    jne bad",
                "    mov eax, 2",
                "    mov ebx, ok_msg",
                "    mov ecx, 1",
                "    int 0x80",
                "    jmp done",
                "bad:",
                "    mov eax, 2",
                "    mov ebx, bad_msg",
                "    mov ecx, 1",
                "    int 0x80",
                "done:",
                "    mov eax, 1",
                "    xor ebx, ebx",
                "    int 0x80",
                "section .data",
                "p1:",
                "    dd 10",
                "org 0x402000",
                "p2:",
                "    dd 20",
                "org 0x403000",
                "p3:",
                "    dd 30",
                "ok_msg:",
                "    db 79",
                "bad_msg:",
                "    db 88"));
        Loader loader = poolLoader(program);
        Process first = loader.getKernel().getRunning();
        loader.getCpu().run(1000);

        assertEquals("O", loader.getConsole().getOutputText(),
                "the reloaded page holds the value written before the"
                        + " eviction");
        assertEquals(ProcessState.TERMINATED, first.getState());
        assertEquals(0, first.getExitCode());
        assertEquals(0, first.getFaultVector());
        assertEquals(CpuState.STOPPED, loader.getCpu().getState());
        PageFaultHandler handler = loader.getPageFaultHandler();
        assertEquals(4, handler.getServedFaultCount(),
                "three data pages plus one reload");
        assertEquals(2, handler.getEvictionCount(),
                "the third and the fourth touch each freed a frame");
    }
}