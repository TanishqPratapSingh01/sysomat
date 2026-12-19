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
package pub.source.sysomat.ui;

import pub.source.sysomat.lang.Loader;
import pub.source.sysomat.machine.PhysicalMemory;
import pub.source.sysomat.machine.cpu.Registers;
import pub.source.sysomat.machine.mmu.Mmu;

/**
 * Read-only memory access for the machine views (task T7.2). It
 * translates a virtual address to its physical address by walking the
 * page tables <em>without</em> side effects — unlike
 * {@link Mmu#translateAddress}, which updates the A/D bits and the TLB
 * and throws on absent pages. The views must observe the machine
 * without changing it, so this class only reads.
 *
 * <p>With paging disabled ({@code cr0.PG == 0}) the translation is the
 * identity (AGENTS.md section 4.4). An unmapped or swapped address
 * translates to {@link #UNMAPPED} and reads to {@code -1} instead of
 * throwing. The class is headless.</p>
 */
public final class MemoryReader {

    /** Returned by {@link #translate} for an unmapped address. */
    public static final int UNMAPPED = -1;

    private static final int PAGE_MASK = ~Mmu.OFFSET_MASK;

    private final Loader loader;

    /**
     * Creates a read-only memory accessor for the given machine.
     *
     * @param loader the machine to read, not {@code null}
     */
    public MemoryReader(Loader loader) {
        if (loader == null) {
            throw new IllegalArgumentException("loader must not be null");
        }
        this.loader = loader;
    }

    /**
     * Translates one virtual address to its physical address by a
     * side-effect-free page walk with the current {@code cr3}.
     *
     * @param virtualAddress the virtual address
     * @return the physical address, or {@link #UNMAPPED} if the walk
     *         finds no present entry
     */
    public int translate(int virtualAddress) {
        Registers registers = loader.getRegisters();
        if ((registers.getCr0() & Registers.CR0_PG) == 0) {
            return inRam(virtualAddress, 1) ? virtualAddress : UNMAPPED;
        }
        PhysicalMemory memory = loader.getMemory();
        int directoryBase = registers.getCr3() & Mmu.FRAME_MASK;
        int directoryEntry = readPhysicalWord(memory,
                directoryBase + ((virtualAddress >>> 22) & 0x3FF) * 4);
        if ((directoryEntry & Mmu.ENTRY_PRESENT) == 0) {
            return UNMAPPED;
        }
        int tableBase = directoryEntry & Mmu.FRAME_MASK;
        int leafEntry = readPhysicalWord(memory,
                tableBase + ((virtualAddress >>> 12) & 0x3FF) * 4);
        if ((leafEntry & Mmu.ENTRY_PRESENT) == 0) {
            return UNMAPPED;
        }
        int physical = (leafEntry & Mmu.FRAME_MASK)
                | (virtualAddress & Mmu.OFFSET_MASK);
        return inRam(physical, 1) ? physical : UNMAPPED;
    }

    /**
     * Reads one byte at a virtual address.
     *
     * @param virtualAddress the virtual address
     * @return the byte as {@code 0..255}, or {@code -1} if the address
     *         is unmapped
     */
    public int readByte(int virtualAddress) {
        int physical = translate(virtualAddress);
        return physical == UNMAPPED ? -1 : readPhysicalByte(physical);
    }

    /**
     * Reads one 32-bit word (little endian) at a virtual address.
     *
     * @param virtualAddress the virtual address
     * @return the word, or {@code 0} if any byte is unmapped
     */
    public int readWord(int virtualAddress) {
        int value = 0;
        for (int i = 0; i < 4; i++) {
            int byteValue = readByte(virtualAddress + i);
            if (byteValue < 0) {
                return 0;
            }
            value |= byteValue << (8 * i);
        }
        return value;
    }

    /**
     * Reads {@code count} bytes starting at a virtual address into
     * {@code into}, translating once per page and re-translating only
     * when a page boundary is crossed. Unmapped bytes are stored as
     * {@code -1}. This is the fast path for the hexdump and the
     * disassembly view.
     *
     * @param virtualAddress the first virtual address
     * @param count          the number of bytes to read
     * @param into           the target array, at least {@code count}
     *                       entries long
     */
    public void readBytes(int virtualAddress, int count, int[] into) {
        int startPage = virtualAddress & PAGE_MASK;
        int physical = translate(virtualAddress);
        for (int i = 0; i < count; i++) {
            int bytePhysical;
            if (physical != UNMAPPED
                    && ((virtualAddress + i) & PAGE_MASK) == startPage) {
                bytePhysical = physical + i;
            } else {
                bytePhysical = translate(virtualAddress + i);
            }
            into[i] = bytePhysical == UNMAPPED
                    ? -1 : readPhysicalByte(bytePhysical);
        }
    }

    private int readPhysicalByte(int physical) {
        return inRam(physical, 1)
                ? loader.getMemory().readByte(physical) & 0xFF : -1;
    }

    private static int readPhysicalWord(PhysicalMemory memory, int address) {
        if (!inRamStatic(memory, address, 4)) {
            return 0;
        }
        return memory.readWord(address);
    }

    private static boolean inRamStatic(PhysicalMemory memory, int address,
            int length) {
        if (address < 0 || length < 0) {
            return false;
        }
        return address <= memory.size() - length;
    }

    private boolean inRam(int address, int length) {
        return inRamStatic(loader.getMemory(), address, length);
    }
}