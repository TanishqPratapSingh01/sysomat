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
package de.hawhhamburg.sysomat.machine.cpu;

import de.hawhhamburg.sysomat.machine.MemoryBus;

/**
 * A view onto the trap frame the machine builds on the stack when it
 * delivers an exception or interrupt (AGENTS.md section 4.3,
 * {@code docs/ISA.md} section 5). The layout, from low to high
 * addresses, is:
 *
 * <pre>
 * ring switch:  eip, cs, eflags, savedEsp, savedSs, [errorCode]
 * same level:   eip, cs, eflags, [errorCode]
 * </pre>
 *
 * The frame base is the stack pointer after the pushes, so it points at
 * {@code eip}. Handlers may edit the frame; after a Java handler
 * returns the machine restores the interrupted context from it, exactly
 * like an {@code iret} would. The error code sits above {@code eflags}
 * (a deviation from the 80386, where it sits below {@code eip});
 * {@code iret} ignores it.
 */
public class TrapFrame {

    private final MemoryBus bus;
    private final int base;
    private final int vector;
    private final boolean ringSwitch;
    private final int errorCode;

    /**
     * @param bus the memory bus the frame lives in
     * @param base the frame base, the {@code esp} after the pushes
     * @param vector the delivered vector
     * @param ringSwitch whether the delivery switched from ring 3 to 0
     * @param errorCode the error code, or {@code -1} when the vector has
     *            none
     */
    public TrapFrame(MemoryBus bus, int base, int vector, boolean ringSwitch,
            int errorCode) {
        this.bus = bus;
        this.base = base;
        this.vector = vector;
        this.ringSwitch = ringSwitch;
        this.errorCode = errorCode;
    }

    /**
     * @return the delivered vector
     */
    public int getVector() {
        return vector;
    }

    /**
     * @return true when the delivery switched from ring 3 to ring 0
     */
    public boolean isRingSwitch() {
        return ringSwitch;
    }

    /**
     * @return true when this vector carries an error code (8, 13, 14)
     */
    public boolean hasErrorCode() {
        return errorCode >= 0;
    }

    /**
     * @return the error code
     * @throws IllegalStateException when the vector has no error code
     */
    public int getErrorCode() {
        requireErrorCode();
        return errorCode;
    }

    /**
     * @param errorCode the new error code value
     * @throws IllegalStateException when the vector has no error code
     */
    public void setErrorCode(int errorCode) {
        requireErrorCode();
        bus.writeWord(errorCodeOffset(), errorCode);
    }

    /**
     * @return the saved {@code eip}
     */
    public int getEip() {
        return bus.readWord(base);
    }

    /**
     * @param eip the new {@code eip} the machine resumes with
     */
    public void setEip(int eip) {
        bus.writeWord(base, eip);
    }

    /**
     * @return the saved pseudo code selector
     */
    public int getCs() {
        return bus.readWord(base + 4);
    }

    /**
     * @param cs the new pseudo code selector; its CPL becomes the current
     *            one after the implicit or explicit {@code iret}
     */
    public void setCs(int cs) {
        bus.writeWord(base + 4, cs);
    }

    /**
     * @return the saved {@code eflags}
     */
    public int getEflags() {
        return bus.readWord(base + 8);
    }

    /**
     * @param eflags the new flags value restored by the {@code iret}
     */
    public void setEflags(int eflags) {
        bus.writeWord(base + 8, eflags);
    }

    /**
     * @return the user stack pointer saved on a ring switch
     * @throws IllegalStateException without a ring switch
     */
    public int getSavedEsp() {
        requireRingSwitch();
        return bus.readWord(base + 12);
    }

    /**
     * @param esp the new user stack pointer
     * @throws IllegalStateException without a ring switch
     */
    public void setSavedEsp(int esp) {
        requireRingSwitch();
        bus.writeWord(base + 12, esp);
    }

    /**
     * @return the user stack segment saved on a ring switch; EDU32 has
     *         no {@code ss} register, the value is always the user
     *         pseudo-selector
     * @throws IllegalStateException without a ring switch
     */
    public int getSavedSs() {
        requireRingSwitch();
        return bus.readWord(base + 16);
    }

    /**
     * @param ss the new user stack segment value
     * @throws IllegalStateException without a ring switch
     */
    public void setSavedSs(int ss) {
        requireRingSwitch();
        bus.writeWord(base + 16, ss);
    }

    private int errorCodeOffset() {
        return ringSwitch ? base + 20 : base + 12;
    }

    private void requireErrorCode() {
        if (!hasErrorCode()) {
            throw new IllegalStateException("vector " + vector
                    + " has no error code");
        }
    }

    private void requireRingSwitch() {
        if (!ringSwitch) {
            throw new IllegalStateException("no ring switch, vector " + vector);
        }
    }
}