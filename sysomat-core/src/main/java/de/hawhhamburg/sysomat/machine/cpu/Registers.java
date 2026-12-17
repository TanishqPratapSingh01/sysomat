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

/**
 * The EDU32 register file (AGENTS.md section 4.1): general purpose
 * registers with low-byte aliases for {@code eax}, {@code ebx},
 * {@code ecx} and {@code edx}, the flags register, the control registers
 * {@code cr0}, {@code cr2} and {@code cr3}, the interrupt descriptor table
 * register {@code idtr}, the kernel stack pointer {@code ksp} (which
 * replaces the 80386 TSS) and the current privilege level (0 or 3).
 *
 * <p>There is no segmenting and no GDT; {@code esi} and {@code edi} are
 * not part of EDU32. All values are unsigned 32-bit patterns held in
 * Java {@code int}s.</p>
 *
 * <p>The class supports a simple little-endian serialization used for
 * snapshots and tests; see {@link #toBytes()} and {@link #fromBytes(byte[])}.</p>
 */
public class Registers {

    /** Carry flag, eflags bit 0. */
    public static final int FLAG_CF = 1 << 0;
    /** Zero flag, eflags bit 6. */
    public static final int FLAG_ZF = 1 << 6;
    /** Sign flag, eflags bit 7. */
    public static final int FLAG_SF = 1 << 7;
    /** Interrupt-enable flag, eflags bit 9. */
    public static final int FLAG_IF = 1 << 9;
    /** Overflow flag, eflags bit 11. */
    public static final int FLAG_OF = 1 << 11;

    /** Paging-enable bit of {@code cr0}, bit 31. */
    public static final int CR0_PG = 1 << 31;

    /** Pseudo-selector of the kernel code segment (AGENTS.md 4.3). */
    public static final int KERNEL_CS = 0x08;
    /** Pseudo-selector of the kernel stack segment (AGENTS.md 4.3). */
    public static final int KERNEL_SS = 0x10;
    /** Pseudo-selector of the user code segment (AGENTS.md 4.3). */
    public static final int USER_CS = 0x1B;
    /** Pseudo-selector of the user stack segment (AGENTS.md 4.3). */
    public static final int USER_SS = 0x23;

    /** Magic of the serialized form, ASCII "SYSC". */
    static final int SERIAL_MAGIC = 0x43535953;
    /** Version of the serialized form. */
    static final int SERIAL_VERSION = 1;
    /** Byte length of the serialized form. */
    public static final int SERIAL_SIZE = 8 + 14 * 4;

    private int eax;
    private int ebx;
    private int ecx;
    private int edx;
    private int ebp;
    private int esp;
    private int eip;
    private int eflags;
    private int cr0;
    private int cr2;
    private int cr3;
    private int idtr;
    private int ksp;
    private int cpl;

    /**
     * Creates a register file in its power-on state: all values zero,
     * CPL 0.
     */
    public Registers() {
        zeroOut();
    }

    /** Resets all registers to their power-on state. */
    public void reset() {
        zeroOut();
    }

    private void zeroOut() {
        eax = 0;
        ebx = 0;
        ecx = 0;
        edx = 0;
        ebp = 0;
        esp = 0;
        eip = 0;
        eflags = 0;
        cr0 = 0;
        cr2 = 0;
        cr3 = 0;
        idtr = 0;
        ksp = 0;
        cpl = 0;
    }

    /** @return the {@code eax} register */
    public int getEax() {
        return eax;
    }

    /** @param eax new {@code eax} value */
    public void setEax(int eax) {
        this.eax = eax;
    }

    /** @return the {@code ebx} register */
    public int getEbx() {
        return ebx;
    }

    /** @param ebx new {@code ebx} value */
    public void setEbx(int ebx) {
        this.ebx = ebx;
    }

    /** @return the {@code ecx} register */
    public int getEcx() {
        return ecx;
    }

    /** @param ecx new {@code ecx} value */
    public void setEcx(int ecx) {
        this.ecx = ecx;
    }

    /** @return the {@code edx} register */
    public int getEdx() {
        return edx;
    }

    /** @param edx new {@code edx} value */
    public void setEdx(int edx) {
        this.edx = edx;
    }

    /** @return the {@code ebp} register */
    public int getEbp() {
        return ebp;
    }

    /** @param ebp new {@code ebp} value */
    public void setEbp(int ebp) {
        this.ebp = ebp;
    }

    /** @return the {@code esp} register */
    public int getEsp() {
        return esp;
    }

    /** @param esp new {@code esp} value */
    public void setEsp(int esp) {
        this.esp = esp;
    }

    /** @return the {@code eip} register */
    public int getEip() {
        return eip;
    }

    /** @param eip new {@code eip} value */
    public void setEip(int eip) {
        this.eip = eip;
    }

    /** @return the raw {@code eflags} value */
    public int getEflags() {
        return eflags;
    }

    /** @param eflags new raw {@code eflags} value */
    public void setEflags(int eflags) {
        this.eflags = eflags;
    }

    /**
     * @param flag one of {@link #FLAG_CF}, {@link #FLAG_ZF},
     *             {@link #FLAG_SF}, {@link #FLAG_IF}, {@link #FLAG_OF}
     * @return whether the flag is set
     */
    public boolean getFlag(int flag) {
        checkFlagBit(flag);
        return (eflags & flag) != 0;
    }

    /**
     * Sets or clears one flag, leaving all other bits untouched.
     *
     * @param flag  one of the flag constants above
     * @param value new flag value
     */
    public void setFlag(int flag, boolean value) {
        checkFlagBit(flag);
        if (value) {
            eflags |= flag;
        } else {
            eflags &= ~flag;
        }
    }

    /** @return {@code cr0}, bit 31 ({@link #CR0_PG}) enables paging */
    public int getCr0() {
        return cr0;
    }

    /** @param cr0 new {@code cr0} value */
    public void setCr0(int cr0) {
        this.cr0 = cr0;
    }

    /** @return {@code cr2}, the faulting address of the last page fault */
    public int getCr2() {
        return cr2;
    }

    /** @param cr2 new {@code cr2} value */
    public void setCr2(int cr2) {
        this.cr2 = cr2;
    }

    /** @return {@code cr3}, the physical address of the page directory */
    public int getCr3() {
        return cr3;
    }

    /** @param cr3 new {@code cr3} value */
    public void setCr3(int cr3) {
        this.cr3 = cr3;
    }

    /** @return {@code idtr}, the linear address of the IDT base */
    public int getIdtr() {
        return idtr;
    }

    /** @param idtr new {@code idtr} value */
    public void setIdtr(int idtr) {
        this.idtr = idtr;
    }

    /** @return {@code ksp}, the kernel stack pointer for ring transitions */
    public int getKsp() {
        return ksp;
    }

    /** @param ksp new {@code ksp} value */
    public void setKsp(int ksp) {
        this.ksp = ksp;
    }

    /** @return the current privilege level, 0 or 3 */
    public int getCpl() {
        return cpl;
    }

    /**
     * @param cpl the new privilege level
     * @throws IllegalArgumentException if the level is neither 0 nor 3
     */
    public void setCpl(int cpl) {
        if (cpl != 0 && cpl != 3) {
            throw new IllegalArgumentException("CPL must be 0 or 3, was " + cpl);
        }
        this.cpl = cpl;
    }

    /**
     * Maps a pseudo-selector from a trap frame to the privilege level it
     * represents (AGENTS.md section 4.3: kernel 0x08/0x10, user
     * 0x1B/0x23).
     *
     * @param selector the pseudo-selector
     * @return 0 for the kernel selectors, 3 for the user selectors
     * @throws IllegalArgumentException for any other value
     */
    public static int cplFromSelector(int selector) {
        if (selector == KERNEL_CS || selector == KERNEL_SS) {
            return 0;
        }
        if (selector == USER_CS || selector == USER_SS) {
            return 3;
        }
        throw new IllegalArgumentException("invalid pseudo-selector: 0x"
                + Integer.toHexString(selector));
    }

    /** @return the low byte of {@code eax} ({@code al}) */
    public int getAl() {
        return eax & 0xFF;
    }

    /** Sets the low byte of {@code eax}, leaving the other bits untouched. */
    public void setAl(int al) {
        eax = (eax & ~0xFF) | (al & 0xFF);
    }

    /** @return the low byte of {@code ebx} ({@code bl}) */
    public int getBl() {
        return ebx & 0xFF;
    }

    /** Sets the low byte of {@code ebx}, leaving the other bits untouched. */
    public void setBl(int bl) {
        ebx = (ebx & ~0xFF) | (bl & 0xFF);
    }

    /** @return the low byte of {@code ecx} ({@code cl}) */
    public int getCl() {
        return ecx & 0xFF;
    }

    /** Sets the low byte of {@code ecx}, leaving the other bits untouched. */
    public void setCl(int cl) {
        ecx = (ecx & ~0xFF) | (cl & 0xFF);
    }

    /** @return the low byte of {@code edx} ({@code dl}) */
    public int getDl() {
        return edx & 0xFF;
    }

    /** Sets the low byte of {@code edx}, leaving the other bits untouched. */
    public void setDl(int dl) {
        edx = (edx & ~0xFF) | (dl & 0xFF);
    }

    /**
     * Reads a register by its event identity.
     *
     * @param id the register
     * @return its current value
     */
    public int get(RegisterId id) {
        switch (id) {
            case EAX: return eax;
            case EBX: return ebx;
            case ECX: return ecx;
            case EDX: return edx;
            case EBP: return ebp;
            case ESP: return esp;
            case EIP: return eip;
            case EFLAGS: return eflags;
            case CR0: return cr0;
            case CR2: return cr2;
            case CR3: return cr3;
            case IDTR: return idtr;
            case KSP: return ksp;
            case CPL: return cpl;
            default: throw new IllegalArgumentException("unknown register: " + id);
        }
    }

    /**
     * Writes a register by its event identity. {@link #setCpl(int)}
     * validates the privilege level.
     *
     * @param id    the register
     * @param value the new value
     */
    public void set(RegisterId id, int value) {
        switch (id) {
            case EAX: eax = value; break;
            case EBX: ebx = value; break;
            case ECX: ecx = value; break;
            case EDX: edx = value; break;
            case EBP: ebp = value; break;
            case ESP: esp = value; break;
            case EIP: eip = value; break;
            case EFLAGS: eflags = value; break;
            case CR0: cr0 = value; break;
            case CR2: cr2 = value; break;
            case CR3: cr3 = value; break;
            case IDTR: idtr = value; break;
            case KSP: ksp = value; break;
            case CPL: setCpl(value); break;
            default: throw new IllegalArgumentException("unknown register: " + id);
        }
    }

    /**
     * Serializes the register file: magic, version, then all values as
     * 32-bit little-endian ints in a fixed order.
     *
     * @return exactly {@link #SERIAL_SIZE} bytes
     */
    public byte[] toBytes() {
        byte[] data = new byte[SERIAL_SIZE];
        int offset = 0;
        offset = putInt(data, offset, SERIAL_MAGIC);
        offset = putInt(data, offset, SERIAL_VERSION);
        offset = putInt(data, offset, eax);
        offset = putInt(data, offset, ebx);
        offset = putInt(data, offset, ecx);
        offset = putInt(data, offset, edx);
        offset = putInt(data, offset, ebp);
        offset = putInt(data, offset, esp);
        offset = putInt(data, offset, eip);
        offset = putInt(data, offset, eflags);
        offset = putInt(data, offset, cr0);
        offset = putInt(data, offset, cr2);
        offset = putInt(data, offset, cr3);
        offset = putInt(data, offset, idtr);
        offset = putInt(data, offset, ksp);
        putInt(data, offset, cpl);
        return data;
    }

    /**
     * Restores a register file from {@link #toBytes()}.
     *
     * @param data the serialized form
     * @return the restored register file
     * @throws IllegalArgumentException if the data is too short, has a
     *         wrong magic or an unknown version
     */
    public static Registers fromBytes(byte[] data) {
        if (data == null || data.length < SERIAL_SIZE) {
            throw new IllegalArgumentException("register serialization too short");
        }
        int offset = 0;
        int magic = getInt(data, offset);
        offset += 4;
        int version = getInt(data, offset);
        offset += 4;
        if (magic != SERIAL_MAGIC || version != SERIAL_VERSION) {
            throw new IllegalArgumentException(
                    "unknown register serialization format: magic=" + magic + " version=" + version);
        }
        Registers registers = new Registers();
        registers.eax = getInt(data, offset);
        offset += 4;
        registers.ebx = getInt(data, offset);
        offset += 4;
        registers.ecx = getInt(data, offset);
        offset += 4;
        registers.edx = getInt(data, offset);
        offset += 4;
        registers.ebp = getInt(data, offset);
        offset += 4;
        registers.esp = getInt(data, offset);
        offset += 4;
        registers.eip = getInt(data, offset);
        offset += 4;
        registers.eflags = getInt(data, offset);
        offset += 4;
        registers.cr0 = getInt(data, offset);
        offset += 4;
        registers.cr2 = getInt(data, offset);
        offset += 4;
        registers.cr3 = getInt(data, offset);
        offset += 4;
        registers.idtr = getInt(data, offset);
        offset += 4;
        registers.ksp = getInt(data, offset);
        offset += 4;
        registers.setCpl(getInt(data, offset));
        return registers;
    }

    /**
     * Restores this register file in place from {@link #toBytes()} —
     * the live instance stays the one the CPU, MMU and kernel use
     * (snapshot restore, task T5.4).
     *
     * @param data the serialized form
     * @throws IllegalArgumentException if the data is too short, has a
     *         wrong magic or an unknown version
     */
    public void restoreFrom(byte[] data) {
        Registers restored = fromBytes(data);
        eax = restored.eax;
        ebx = restored.ebx;
        ecx = restored.ecx;
        edx = restored.edx;
        ebp = restored.ebp;
        esp = restored.esp;
        eip = restored.eip;
        eflags = restored.eflags;
        cr0 = restored.cr0;
        cr2 = restored.cr2;
        cr3 = restored.cr3;
        idtr = restored.idtr;
        ksp = restored.ksp;
        setCpl(restored.getCpl());
    }

    private static int putInt(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >>> 8);
        data[offset + 2] = (byte) (value >>> 16);
        data[offset + 3] = (byte) (value >>> 24);
        return offset + 4;
    }

    private static int getInt(byte[] data, int offset) {
        return (data[offset] & 0xFF)
                | (data[offset + 1] & 0xFF) << 8
                | (data[offset + 2] & 0xFF) << 16
                | (data[offset + 3] & 0xFF) << 24;
    }

    private static void checkFlagBit(int flag) {
        if (flag != FLAG_CF && flag != FLAG_ZF && flag != FLAG_SF && flag != FLAG_IF
                && flag != FLAG_OF) {
            throw new IllegalArgumentException("unknown flag bit: " + flag);
        }
    }
}