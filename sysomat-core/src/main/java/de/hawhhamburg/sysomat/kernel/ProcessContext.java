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

import de.hawhhamburg.sysomat.machine.cpu.Registers;

/**
 * The saved execution context of a process (task T5.1): everything a
 * context switch has to carry between two runs of a process. It is the
 * payload of the trap frame (the general-purpose registers and
 * {@code eflags}, AGENTS.md section 4.3) extended by the two values the
 * trap frame does not hold: the page-directory base {@code cr3} and the
 * kernel-stack pointer {@code ksp} (AGENTS.md section 4.4).
 *
 * <p>{@link #captureFrom(Registers)} snapshots the live register file
 * into this context, {@link #applyTo(Registers)} restores it. The
 * context switch of {@link Kernel} uses both; while a trap is being
 * serviced the live {@code esp} and {@code eflags} are the kernel-side
 * values, and the kernel corrects them from the trap frame before
 * capturing (see {@link Kernel#switchTo(Process, de.hawhhamburg.sysomat.machine.cpu.TrapFrame)}).</p>
 */
public class ProcessContext {

    private int eax;
    private int ebx;
    private int ecx;
    private int edx;
    private int ebp;
    private int esp;
    private int eip;
    private int eflags;
    private int cr3;
    private int ksp;

    /** Creates an all-zero context; every field must be set before use. */
    public ProcessContext() {
    }

    /**
     * Snapshots the general-purpose registers and {@code eflags} plus
     * {@code cr3} and {@code ksp} from the live register file.
     *
     * @param registers the live register file, not {@code null}
     */
    public void captureFrom(Registers registers) {
        eax = registers.getEax();
        ebx = registers.getEbx();
        ecx = registers.getEcx();
        edx = registers.getEdx();
        ebp = registers.getEbp();
        esp = registers.getEsp();
        eip = registers.getEip();
        eflags = registers.getEflags();
        cr3 = registers.getCr3();
        ksp = registers.getKsp();
    }

    /**
     * Writes this context into the live register file. The CPL is not
     * part of the context: user processes always run in ring 3 and the
     * trap delivery restores it from the frame's code selector.
     *
     * @param registers the live register file, not {@code null}
     */
    public void applyTo(Registers registers) {
        registers.setEax(eax);
        registers.setEbx(ebx);
        registers.setEcx(ecx);
        registers.setEdx(edx);
        registers.setEbp(ebp);
        registers.setEsp(esp);
        registers.setEip(eip);
        registers.setEflags(eflags);
        registers.setCr3(cr3);
        registers.setKsp(ksp);
    }

    /** @return the saved {@code eax} */
    public int getEax() {
        return eax;
    }

    /** @param eax the new {@code eax} */
    public void setEax(int eax) {
        this.eax = eax;
    }

    /** @return the saved {@code ebx} */
    public int getEbx() {
        return ebx;
    }

    /** @param ebx the new {@code ebx} */
    public void setEbx(int ebx) {
        this.ebx = ebx;
    }

    /** @return the saved {@code ecx} */
    public int getEcx() {
        return ecx;
    }

    /** @param ecx the new {@code ecx} */
    public void setEcx(int ecx) {
        this.ecx = ecx;
    }

    /** @return the saved {@code edx} */
    public int getEdx() {
        return edx;
    }

    /** @param edx the new {@code edx} */
    public void setEdx(int edx) {
        this.edx = edx;
    }

    /** @return the saved {@code ebp} */
    public int getEbp() {
        return ebp;
    }

    /** @param ebp the new {@code ebp} */
    public void setEbp(int ebp) {
        this.ebp = ebp;
    }

    /** @return the saved user stack pointer */
    public int getEsp() {
        return esp;
    }

    /** @param esp the new user stack pointer */
    public void setEsp(int esp) {
        this.esp = esp;
    }

    /** @return the saved instruction pointer */
    public int getEip() {
        return eip;
    }

    /** @param eip the new instruction pointer */
    public void setEip(int eip) {
        this.eip = eip;
    }

    /** @return the saved flags */
    public int getEflags() {
        return eflags;
    }

    /** @param eflags the new flags */
    public void setEflags(int eflags) {
        this.eflags = eflags;
    }

    /** @return the saved page-directory base */
    public int getCr3() {
        return cr3;
    }

    /** @param cr3 the new page-directory base */
    public void setCr3(int cr3) {
        this.cr3 = cr3;
    }

    /** @return the saved kernel-stack pointer */
    public int getKsp() {
        return ksp;
    }

    /** @param ksp the new kernel-stack pointer */
    public void setKsp(int ksp) {
        this.ksp = ksp;
    }
}