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
package de.hawhhamburg.sysomat.machine.mmu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.hawhhamburg.sysomat.machine.PhysicalMemory;
import de.hawhhamburg.sysomat.machine.cpu.PageFaultException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the paging unit of task T3.1 (AGENTS.md section 4.4):
 * translation, #PF error codes, U/S and R/W including the ring-0
 * behaviour, the A/D bits and the reverse lookup.
 */
class MmuTest {

    /** Physical base of the page directory. */
    private static final int PD = 0x3000;
    /** Physical base of the page table. */
    private static final int PT = 0x4000;
    /** A virtual page used by the tests. */
    private static final int VIRT = 0x00400000;
    /** A physical page used by the tests. */
    private static final int PHYS = 0x1000;

    private PhysicalMemory memory;
    private Mmu mmu;

    @BeforeEach
    void setUpMmu() {
        memory = new PhysicalMemory(64 * 1024);
        mmu = new Mmu(memory);
    }

    @Test
    void translatesPresentPage() {
        map(VIRT, PHYS, Mmu.ENTRY_PRESENT | Mmu.ENTRY_RW | Mmu.ENTRY_US);
        assertEquals(PHYS + 0x123, mmu.translateAddress(VIRT + 0x123, 0, PD, false));
        assertEquals(PHYS + 0xFFF, mmu.translateAddress(VIRT + 0xFFF, 3, PD, false),
                "ring 3 may read a user page");
    }

    @Test
    void missingDirectoryEntryFaultsAsNotPresent() {
        PageFaultException fault = assertThrows(PageFaultException.class,
                () -> mmu.translateAddress(VIRT, 0, PD, false));
        assertEquals(14, fault.getVector());
        assertEquals(0, fault.getErrorCode(), "read from ring 0, not present");
        assertEquals(VIRT, fault.getFaultAddress());
    }

    @Test
    void missingLeafEntryFaultsAsNotPresent() {
        // directory present, leaf not present
        memory.writeWord(PD + ((VIRT >>> 22) & 0x3FF) * 4, PT | Mmu.ENTRY_PRESENT);
        PageFaultException fault = assertThrows(PageFaultException.class,
                () -> mmu.translateAddress(VIRT, 3, PD, true));
        assertEquals(6, fault.getErrorCode(), "write from ring 3: bits 1 and 2");
    }

    @Test
    void kernelPageFromRing3FaultsAsProtectionViolation() {
        map(VIRT, PHYS, Mmu.ENTRY_PRESENT | Mmu.ENTRY_RW); // no U/S
        PageFaultException fault = assertThrows(PageFaultException.class,
                () -> mmu.translateAddress(VIRT, 3, PD, false));
        assertEquals(5, fault.getErrorCode(),
                "read from ring 3: protection (bit 0) and ring (bit 2)");
        // ring 0 may read the same page
        assertEquals(PHYS, mmu.translateAddress(VIRT, 0, PD, false));
    }

    @Test
    void readOnlyPageWriteFromRing3Faults() {
        map(VIRT, PHYS, Mmu.ENTRY_PRESENT | Mmu.ENTRY_US); // no R/W
        PageFaultException fault = assertThrows(PageFaultException.class,
                () -> mmu.translateAddress(VIRT, 3, PD, true));
        assertEquals(7, fault.getErrorCode(),
                "write from ring 3: protection, write and ring bits");
        assertEquals(PHYS, mmu.translateAddress(VIRT, 3, PD, false),
                "reading a read-only user page works");
    }

    @Test
    void ring0IgnoresReadWriteBit() {
        map(VIRT, PHYS, Mmu.ENTRY_PRESENT | Mmu.ENTRY_US); // no R/W
        assertEquals(PHYS, mmu.translateAddress(VIRT, 0, PD, true),
                "ring 0 writes read-only pages, like the 80386");
    }

    @Test
    void readSetsAccessedBit() {
        map(VIRT, PHYS, Mmu.ENTRY_PRESENT | Mmu.ENTRY_RW | Mmu.ENTRY_US);
        mmu.translateAddress(VIRT, 0, PD, false);
        int leaf = leafEntry();
        assertTrue((leaf & Mmu.ENTRY_ACCESSED) != 0, "A bit set");
        assertTrue((leaf & Mmu.ENTRY_DIRTY) == 0, "D bit untouched");
    }

    @Test
    void writeSetsAccessedAndDirtyBits() {
        map(VIRT, PHYS, Mmu.ENTRY_PRESENT | Mmu.ENTRY_RW | Mmu.ENTRY_US);
        mmu.translateAddress(VIRT, 0, PD, true);
        int leaf = leafEntry();
        assertTrue((leaf & Mmu.ENTRY_ACCESSED) != 0, "A bit set");
        assertTrue((leaf & Mmu.ENTRY_DIRTY) != 0, "D bit set");
    }

    @Test
    void swappedPageFaultsAsNotPresent() {
        // P=0, bit 9 set, swap slot 7 in bits 31-12
        map(VIRT, 0x7 << 12, Mmu.ENTRY_SWAPPED);
        PageFaultException fault = assertThrows(PageFaultException.class,
                () -> mmu.translateAddress(VIRT, 0, PD, false));
        assertEquals(0, fault.getErrorCode(), "not present, ring 0 read");
    }

    @Test
    void reverseLookupDeliversAllHits() {
        // Two virtual pages map to the same physical page.
        map(0x00400000, PHYS, Mmu.ENTRY_PRESENT | Mmu.ENTRY_US);
        map(0x00401000, PHYS, Mmu.ENTRY_PRESENT | Mmu.ENTRY_US);
        List<Integer> hits = mmu.findVirtualPages(PHYS + 0x50, PD);
        assertEquals(List.of(0x00400000, 0x00401000), hits,
                "all virtual pages of the frame, ascending");
        assertEquals(List.of(), mmu.findVirtualPages(0x2000, PD),
                "an unmapped frame has no hits");
    }

    @Test
    void constructorRejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> new Mmu(null));
    }

    // --- helpers ---

    /**
     * Maps one virtual page to a physical page and builds the directory
     * and table entries for it.
     */
    private void map(int virtualBase, int physicalBase, int leafFlags) {
        memory.writeWord(PD + ((virtualBase >>> 22) & 0x3FF) * 4,
                PT | Mmu.ENTRY_PRESENT);
        memory.writeWord(PT + ((virtualBase >>> 12) & 0x3FF) * 4,
                physicalBase | leafFlags);
    }

    private int leafEntry() {
        return memory.readWord(PT + ((VIRT >>> 12) & 0x3FF) * 4);
    }
}