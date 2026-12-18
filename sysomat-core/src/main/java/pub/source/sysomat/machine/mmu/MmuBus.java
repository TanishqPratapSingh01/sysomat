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
package pub.source.sysomat.machine.mmu;

import pub.source.sysomat.machine.MemoryBus;
import pub.source.sysomat.machine.cpu.Registers;

/**
 * The memory bus of a paged machine (AGENTS.md section 4.4): with
 * {@code cr0.PG} set it translates every access through the {@link Mmu}
 * and serves the physical address from the backing bus; with PG clear it
 * passes addresses through unchanged (virtual = physical, no page
 * protection).
 *
 * <p>Accesses that cross a page boundary are translated page by page
 * before the first byte is read or written, so a fault leaves no partial
 * effect. The bus reads the privilege level and the control registers
 * live from the given {@link Registers}, which the CPU updates as
 * instructions execute.</p>
 */
public class MmuBus implements MemoryBus {

    private final MemoryBus backing;
    private final Registers registers;
    private final Mmu mmu;

    /**
     * Creates a paging bus with the default TLB capacity.
     *
     * @param backing   the bus served for physical addresses (typically
     *                  a device bus over RAM); never {@code null}
     * @param registers the live register file for PG, {@code cr3} and
     *                  the CPL; never {@code null}
     */
    public MmuBus(MemoryBus backing, Registers registers) {
        this(backing, registers, Tlb.DEFAULT_CAPACITY);
    }

    /**
     * Creates a paging bus with the given TLB capacity.
     *
     * @param backing     the bus served for physical addresses; never
     *                    {@code null}
     * @param registers   the live register file for PG, {@code cr3} and
     *                    the CPL; never {@code null}
     * @param tlbCapacity the number of TLB entries
     */
    public MmuBus(MemoryBus backing, Registers registers, int tlbCapacity) {
        if (backing == null) {
            throw new IllegalArgumentException("backing bus must not be null");
        }
        if (registers == null) {
            throw new IllegalArgumentException("registers must not be null");
        }
        this.backing = backing;
        this.registers = registers;
        this.mmu = new Mmu(backing, tlbCapacity);
    }

    /**
     * The MMU used for translation.
     *
     * @return the MMU used for translation, for reverse lookups and
     *         debugging
     */
    public Mmu getMmu() {
        return mmu;
    }

    private boolean pagingEnabled() {
        return (registers.getCr0() & Registers.CR0_PG) != 0;
    }

    /**
     * {@inheritDoc}
     *
     * <p>With paging enabled the virtual address is translated through
     * the {@link Mmu} first; a fault leaves no partial effect.
     */
    @Override
    public int readByte(int address) {
        if (!pagingEnabled()) {
            return backing.readByte(address);
        }
        return backing.readByte(translate(address, false));
    }

    /**
     * {@inheritDoc}
     *
     * <p>With paging enabled a word access that crosses a page boundary
     * is translated page by page before the first byte is read.
     */
    @Override
    public int readWord(int address) {
        if (!pagingEnabled()) {
            return backing.readWord(address);
        }
        if (!crossesPageBoundary(address, 4)) {
            return backing.readWord(translate(address, false));
        }
        // Straddling access: translate every byte first, read nothing
        // before all pages are known to be accessible.
        int[] physical = translateAll(address, 4, false);
        int value = 0;
        for (int i = 0; i < 4; i++) {
            value |= backing.readByte(physical[i]) << (i * 8);
        }
        return value;
    }

    /**
     * {@inheritDoc}
     *
     * <p>With paging enabled the virtual address is translated through
     * the {@link Mmu} first; a fault leaves no partial effect.
     */
    @Override
    public void writeByte(int address, int value) {
        if (!pagingEnabled()) {
            backing.writeByte(address, value);
            return;
        }
        backing.writeByte(translate(address, true), value);
    }

    /**
     * {@inheritDoc}
     *
     * <p>With paging enabled a word access that crosses a page boundary
     * is translated page by page before the first byte is written, so a
     * fault leaves the access without any partial effect.
     */
    @Override
    public void writeWord(int address, int value) {
        if (!pagingEnabled()) {
            backing.writeWord(address, value);
            return;
        }
        if (!crossesPageBoundary(address, 4)) {
            backing.writeWord(translate(address, true), value);
            return;
        }
        // Translate everything first: a fault leaves the access without
        // any partial effect.
        int[] physical = translateAll(address, 4, true);
        for (int i = 0; i < 4; i++) {
            backing.writeByte(physical[i], value >>> (i * 8));
        }
    }

    private int translate(int virtualAddress, boolean write) {
        return mmu.translateAddress(virtualAddress, registers.getCpl(),
                registers.getCr3(), write);
    }

    private int[] translateAll(int virtualAddress, int size, boolean write) {
        int[] physical = new int[size];
        for (int i = 0; i < size; i++) {
            physical[i] = translate(virtualAddress + i, write);
        }
        return physical;
    }

    private static boolean crossesPageBoundary(int address, int size) {
        return (address & Mmu.OFFSET_MASK) + size > Mmu.PAGE_SIZE;
    }
}