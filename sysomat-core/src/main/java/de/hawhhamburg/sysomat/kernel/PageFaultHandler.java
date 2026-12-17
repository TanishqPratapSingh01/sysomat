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

import de.hawhhamburg.sysomat.machine.MemoryBus;
import de.hawhhamburg.sysomat.machine.MemoryRangeException;
import de.hawhhamburg.sysomat.machine.cpu.InterruptHandler;
import de.hawhhamburg.sysomat.machine.cpu.Registers;
import de.hawhhamburg.sysomat.machine.cpu.TrapFrame;
import de.hawhhamburg.sysomat.machine.devices.SwapDevice;
import de.hawhhamburg.sysomat.machine.mmu.Mmu;
import de.hawhhamburg.sysomat.machine.mmu.Tlb;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * The Java page-fault handler of task T3.3 (AGENTS.md sections 3.3 and
 * 4.4): the default strategy for vector 14 while no guest handler is
 * registered. It is registered like any Java handler with
 * {@code registerInterruptHandler(14, dpl, handler)}; the machine
 * builds the same trap frame for it and retries the faulting
 * instruction after it returns.
 *
 * <p>The handler serves faults on pages that start in the swap: it
 * takes a frame from the {@link FramePool}, evicts the oldest loaded
 * non-pinned page when the pool is empty (swapping it out first when
 * its dirty bit is set), loads the faulting page in through the
 * {@link SwapDevice} and rewrites its leaf entry. The machine then
 * repeats the instruction, which now translates.</p>
 *
 * <p>Pinned pages (code and stack by default) live in fixed frames
 * outside the pool and are never evicted. After an eviction the TLB is
 * flushed explicitly: the evicted page's cached translation is stale,
 * and guest code has no invalidation instruction (AGENTS.md section
 * 4.4, {@code docs/ISA.md} section 7.2.1).</p>
 *
 * <p>Faults the handler cannot serve raise an
 * {@link UnservedPageFaultException} with the typed cause; the machine
 * restores the interrupted context before the exception leaves the
 * step. The handler is kernel code: it trusts its configuration and
 * reports configuration mistakes as {@link IllegalStateException}.</p>
 */
public class PageFaultHandler implements InterruptHandler {

    /** The exception vector the handler serves. */
    public static final int PAGE_FAULT_VECTOR = 14;

    private final MemoryBus ram;
    private final Tlb tlb;
    private final SwapDevice swap;
    private final FramePool pool;
    private final Map<Integer, PageInfo> pages = new HashMap<>();
    private final ArrayDeque<Integer> loadedOrder = new ArrayDeque<>();
    private UnservedPageFaultException lastUnserved;

    /**
     * @param ram  the RAM bus for page tables and page copies; never
     *             {@code null}
     * @param tlb  the TLB to flush after an eviction; never {@code null}
     * @param swap the swap device; never {@code null}
     * @param pool the frame pool; never {@code null}
     * @throws IllegalArgumentException if an argument is {@code null}
     */
    public PageFaultHandler(MemoryBus ram, Tlb tlb, SwapDevice swap, FramePool pool) {
        if (ram == null || tlb == null || swap == null || pool == null) {
            throw new IllegalArgumentException("no argument may be null");
        }
        this.ram = ram;
        this.tlb = tlb;
        this.swap = swap;
        this.pool = pool;
    }

    /**
     * Registers a page that is loaded and pinned: it lives in a fixed
     * frame outside the pool, is never evicted and does not count
     * towards the pool (code and stack by default).
     *
     * @param virtualPage the virtual page number (address &gt;&gt;&gt; 12)
     * @param frame       the physical frame, page aligned
     * @param permissions the leaf permission bits to keep, R/W and U/S
     * @throws IllegalArgumentException if the frame is not page aligned
     */
    public void pinPage(int virtualPage, int frame, int permissions) {
        if ((frame & 0xFFF) != 0) {
            throw new IllegalArgumentException("frame must be page aligned: " + frame);
        }
        PageInfo info = new PageInfo();
        info.frame = frame;
        info.pinned = true;
        info.permissions = permissions;
        pages.put(virtualPage, info);
    }

    /**
     * Registers a page that starts in the swap. The page tables must
     * already hold its leaf entry with the swapped bit and the slot
     * (AGENTS.md section 4.4).
     *
     * @param virtualPage the virtual page number
     * @param swapSlot    the swap slot holding the page's content
     * @param permissions the leaf permission bits to install when the
     *            page is loaded, R/W and U/S
     * @throws IllegalArgumentException if the slot is out of range
     */
    public void defineSwappedPage(int virtualPage, int swapSlot, int permissions) {
        if (swapSlot < 0 || swapSlot >= swap.getSlotCount()) {
            throw new IllegalArgumentException(
                    "swap slot out of range: " + swapSlot);
        }
        PageInfo info = new PageInfo();
        info.frame = -1;
        info.swapSlot = swapSlot;
        info.permissions = permissions;
        pages.put(virtualPage, info);
    }

    @Override
    public void handle(int vector, TrapFrame frame, Registers registers) {
        if (vector != PAGE_FAULT_VECTOR) {
            throw new IllegalArgumentException(
                    "page fault handler serves vector " + PAGE_FAULT_VECTOR
                            + ", not " + vector);
        }
        int errorCode = frame.getErrorCode();
        int faultAddress = registers.getCr2();
        int virtualPage = faultAddress >>> 12;
        PageInfo info = pages.get(virtualPage);
        if (info == null) {
            unserved(UnservedPageFaultException.Cause.PAGE_NOT_KNOWN,
                    faultAddress, errorCode);
            return;
        }
        if (info.pinned || info.frame >= 0) {
            // The page tables lost a mapping the handler knows about.
            unserved(UnservedPageFaultException.Cause.STATE_INCONSISTENT,
                    faultAddress, errorCode);
            return;
        }
        serve(info, virtualPage, faultAddress, errorCode, registers);
    }

    /**
     * @return the last fault the handler could not serve, or
     *         {@code null} when every fault was served
     */
    public UnservedPageFaultException getLastUnservedFault() {
        return lastUnserved;
    }

    /**
     * @param virtualPage the virtual page number
     * @return the frame the page is loaded into, or {@code -1} while
     *         it is in the swap; {@code -2} when the page is unknown
     */
    public int getFrameOf(int virtualPage) {
        PageInfo info = pages.get(virtualPage);
        return info == null ? -2 : info.frame;
    }

    /**
     * @param virtualPage the virtual page number
     * @return whether the page is loaded into a frame
     */
    public boolean isLoaded(int virtualPage) {
        PageInfo info = pages.get(virtualPage);
        return info != null && info.frame >= 0;
    }

    private void serve(PageInfo info, int virtualPage, int faultAddress,
            int errorCode, Registers registers) {
        int cr3 = registers.getCr3();
        int leafAddress;
        int leaf;
        try {
            int directory = ram.readWord(directoryAddress(cr3, virtualPage));
            if ((directory & Mmu.ENTRY_PRESENT) == 0) {
                unserved(UnservedPageFaultException.Cause.DIRECTORY_NOT_PRESENT,
                        faultAddress, errorCode);
                return;
            }
            int table = directory & Mmu.FRAME_MASK;
            leafAddress = table + (virtualPage & 0x3FF) * 4;
            leaf = ram.readWord(leafAddress);
        } catch (MemoryRangeException e) {
            unserved(UnservedPageFaultException.Cause.DIRECTORY_NOT_PRESENT,
                    faultAddress, errorCode);
            return;
        }
        if ((leaf & Mmu.ENTRY_PRESENT) != 0) {
            unserved(UnservedPageFaultException.Cause.PROTECTION_VIOLATION,
                    faultAddress, errorCode);
            return;
        }
        if ((leaf & Mmu.ENTRY_SWAPPED) == 0) {
            unserved(UnservedPageFaultException.Cause.PAGE_NOT_MAPPED,
                    faultAddress, errorCode);
            return;
        }
        int slot = (leaf >>> 12) & 0xFFFFF;
        int targetFrame = pool.acquire();
        boolean evicted = false;
        if (targetFrame < 0) {
            targetFrame = evictOldest(cr3);
            if (targetFrame < 0) {
                unserved(UnservedPageFaultException.Cause.NO_FREE_FRAMES,
                        faultAddress, errorCode);
                return;
            }
            evicted = true;
        }
        int status = swap.pageIn(slot, targetFrame);
        if (status != SwapDevice.STATUS_OK) {
            throw new IllegalStateException(
                    "page in failed with swap status " + status);
        }
        int newLeaf = (targetFrame & Mmu.FRAME_MASK)
                | Mmu.ENTRY_PRESENT | Mmu.ENTRY_ACCESSED
                | (info.permissions & (Mmu.ENTRY_RW | Mmu.ENTRY_US));
        ram.writeWord(leafAddress, newLeaf);
        info.frame = targetFrame;
        loadedOrder.addLast(virtualPage);
        if (evicted) {
            // The evicted page's cached translation is stale.
            tlb.flush();
        }
    }

    /**
     * Evicts the oldest loaded non-pinned page: swaps it out when dirty
     * and marks its leaf entry swapped.
     *
     * @return the freed frame, or {@code -1} when nothing is evictable
     */
    private int evictOldest(int cr3) {
        while (!loadedOrder.isEmpty()) {
            int victimPage = loadedOrder.pollFirst();
            PageInfo victim = pages.get(victimPage);
            if (victim == null || victim.pinned || victim.frame < 0) {
                continue;
            }
            int victimLeafAddress;
            int victimLeaf;
            try {
                int directory = ram.readWord(directoryAddress(cr3, victimPage));
                if ((directory & Mmu.ENTRY_PRESENT) == 0) {
                    continue;
                }
                victimLeafAddress = (directory & Mmu.FRAME_MASK)
                        + (victimPage & 0x3FF) * 4;
                victimLeaf = ram.readWord(victimLeafAddress);
            } catch (MemoryRangeException e) {
                continue;
            }
            if ((victimLeaf & Mmu.ENTRY_DIRTY) != 0) {
                int status = swap.pageOut(victim.swapSlot, victim.frame);
                if (status != SwapDevice.STATUS_OK) {
                    throw new IllegalStateException(
                            "page out failed with swap status " + status);
                }
            }
            int swappedLeaf = (victim.swapSlot << 12) | Mmu.ENTRY_SWAPPED
                    | (victimLeaf & (Mmu.ENTRY_RW | Mmu.ENTRY_US));
            ram.writeWord(victimLeafAddress, swappedLeaf);
            pool.release(victim.frame);
            int freed = victim.frame;
            victim.frame = -1;
            return freed;
        }
        return -1;
    }

    private void unserved(UnservedPageFaultException.Cause cause,
            int faultAddress, int errorCode) {
        lastUnserved = new UnservedPageFaultException(cause, faultAddress, errorCode);
        throw lastUnserved;
    }

    private int directoryAddress(int cr3, int virtualPage) {
        return cr3 + ((virtualPage >>> 10) & 0x3FF) * 4;
    }

    private static final class PageInfo {
        private int frame = -1;
        private int swapSlot = -1;
        private int permissions;
        private boolean pinned;
    }
}