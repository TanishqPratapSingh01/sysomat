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
package de.hawhhamburg.sysomat.ui;

import de.hawhhamburg.sysomat.lang.Loader;
import de.hawhhamburg.sysomat.machine.cpu.CpuState;
import de.hawhhamburg.sysomat.machine.cpu.RegisterId;
import de.hawhhamburg.sysomat.machine.cpu.Registers;

/**
 * Live view of the processor state for the register and flags panel
 * (task T7.2). Every getter reads the current machine directly, so the
 * view is always up to date after a step without an explicit refresh;
 * {@link #refresh()} is a no-op that exists so the panel can treat this
 * view like the caching memory views. The class is headless.
 */
public final class CpuView {

    private final Loader loader;

    /**
     * @param loader the machine to observe, not {@code null}
     */
    public CpuView(Loader loader) {
        if (loader == null) {
            throw new IllegalArgumentException("loader must not be null");
        }
        this.loader = loader;
    }

    private Registers registers() {
        return loader.getRegisters();
    }

    /**
     * @param id the register
     * @return its current 32-bit value
     */
    public int getValue(RegisterId id) {
        return registers().get(id);
    }

    /**
     * @param id the register
     * @return its value as {@code 0x} followed by eight hex digits
     */
    public String getHex(RegisterId id) {
        return String.format("0x%08X", getValue(id));
    }

    /**
     * @param id the register
     * @return its value in decimal
     */
    public String getDecimal(RegisterId id) {
        return Integer.toString(getValue(id));
    }

    /** @return the carry flag (CF, bit 0) */
    public boolean isCf() {
        return registers().getFlag(Registers.FLAG_CF);
    }

    /** @return the zero flag (ZF, bit 6) */
    public boolean isZf() {
        return registers().getFlag(Registers.FLAG_ZF);
    }

    /** @return the sign flag (SF, bit 7) */
    public boolean isSf() {
        return registers().getFlag(Registers.FLAG_SF);
    }

    /** @return the interrupt-enable flag (IF, bit 9) */
    public boolean isIf() {
        return registers().getFlag(Registers.FLAG_IF);
    }

    /** @return the overflow flag (OF, bit 11) */
    public boolean isOf() {
        return registers().getFlag(Registers.FLAG_OF);
    }

    /** @return whether paging is enabled ({@code cr0.PG}) */
    public boolean isPagingEnabled() {
        return (registers().getCr0() & Registers.CR0_PG) != 0;
    }

    /** @return the current privilege level (0 or 3) */
    public int getCpl() {
        return registers().getCpl();
    }

    /** @return the instruction pointer */
    public int getEip() {
        return registers().getEip();
    }

    /** @return the machine state */
    public CpuState getState() {
        return loader.getCpu().getState();
    }

    /** @return the logical time in executed instructions and idle ticks */
    public long getLogicalTime() {
        return loader.getCpu().getLogicalTime();
    }

    /**
     * Refresh hook. This view reads the machine live, so there is
     * nothing to update; the method exists so callers can refresh all
     * views uniformly after a step.
     */
    public void refresh() {
        // live reads, nothing to do
    }
}