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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.hawhhamburg.sysomat.machine.MemoryRangeException;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Golden tests for precise CPU faults: #UD for invalid encodings and #DE
 * for division errors. Since task T2.1 the machine delivers faults
 * through the IDT instead of throwing them out of {@code step()}: with
 * no IDT and no Java handler the delivery cascades to #DF and the
 * machine ends in {@link CpuState#CRASHED}. The faulting instruction
 * still leaves no partial changes: {@code eip} points at it and the
 * registers keep their values (see {@code docs/ISA.md} section 4).
 *
 * <p>Bus range errors are different: they are programming errors of the
 * memory layout, not CPU vectors, and still propagate as
 * {@link MemoryRangeException}s.</p>
 */
class FaultGoldenTest extends GoldenTestBase {

    private static final int EAX = 0;
    private static final int EBX = 1;

    // --- #UD: invalid encodings crash the machine ---

    @Test
    void unassignedOpcodeCrashesMachine() {
        expectCrash(InstrBuilder.of(0x03).build());
    }

    @Test
    void highUnassignedOpcodeCrashesMachine() {
        expectCrash(InstrBuilder.of(0xFF).build());
    }

    @Test
    void invalidRegisterCodeCrashesMachine() {
        expectCrash(InstrBuilder.of(OpCodes.MOV_R_RM).reg(6).mode(0).base(0).build());
    }

    @Test
    void invalidAddressingModeCrashesMachine() {
        expectCrash(InstrBuilder.of(OpCodes.MOV_RM_R).mode(5).base(0).build());
    }

    @Test
    void invalidIndexScaleCrashesMachine() {
        expectCrash(InstrBuilder.of(OpCodes.MOV_RM_R).reg(0).mode(4).base(1)
                .index(2).scale(8).build());
    }

    @Test
    void invalidMoveWidthCrashesMachine() {
        expectCrash(InstrBuilder.of(OpCodes.MOVZX).reg(0).mode(2).base(1).width(4)
                .build());
    }

    @Test
    void eightBitDestinationCrashesMachine() {
        // reg code 8 = al; a 32-bit instruction may not store into it
        expectCrash(InstrBuilder.of(OpCodes.MOV_R_RM).reg(8).mode(2).base(1).build());
    }

    // --- #DE: division errors crash the machine ---

    @Test
    void divideByZeroCrashesMachine() {
        cpu.getRegisters().setEax(100);
        cpu.getRegisters().setEbx(0);
        expectCrash(InstrBuilder.of(OpCodes.DIV).reg(EBX).build());
        assertEquals(100, cpu.getRegisters().getEax(), "eax untouched after #DE");
        assertEquals(0, cpu.getRegisters().getEdx(), "edx untouched after #DE");
    }

    @Test
    void idivByZeroCrashesMachine() {
        cpu.getRegisters().setEax(100);
        cpu.getRegisters().setEbx(0);
        expectCrash(InstrBuilder.of(OpCodes.IDIV).reg(EBX).build());
    }

    @Test
    void divideQuotientOverflowCrashesMachine() {
        cpu.getRegisters().setEax(0xFFFFFFFF);
        cpu.getRegisters().setEdx(0xFFFFFFFF);
        cpu.getRegisters().setEbx(1);
        expectCrash(InstrBuilder.of(OpCodes.DIV).reg(EBX).build());
    }

    @Test
    void idivQuotientOverflowCrashesMachine() {
        // dividend = 0xFFFFFFFF80000000 = -2147483648; / -1 = 2147483648
        // does not fit into 32 bits
        cpu.getRegisters().setEax(0x80000000);
        cpu.getRegisters().setEdx(0xFFFFFFFF);
        cpu.getRegisters().setEbx(0xFFFFFFFF);
        expectCrash(InstrBuilder.of(OpCodes.IDIV).reg(EBX).build());
    }

    // --- #GP: privileged instructions in ring 3 crash the machine ---

    @Test
    void hltInRing3CrashesMachine() {
        cpu.getRegisters().setCpl(3);
        expectCrash(InstrBuilder.of(OpCodes.HLT).build());
    }

    @Test
    void cliInRing3CrashesMachine() {
        cpu.getRegisters().setCpl(3);
        expectCrash(InstrBuilder.of(OpCodes.CLI).build());
        assertEquals(0, cpu.getRegisters().getEflags(), "eflags untouched after #GP");
    }

    @Test
    void stiInRing3CrashesMachine() {
        cpu.getRegisters().setCpl(3);
        expectCrash(InstrBuilder.of(OpCodes.STI).build());
        assertEquals(0, cpu.getRegisters().getEflags(), "eflags untouched after #GP");
    }

    @Test
    void privilegedInstructionsAllowedInRing0() {
        execute(InstrBuilder.of(OpCodes.STI).build());
        assertTrue(cpu.getRegisters().getFlag(Registers.FLAG_IF));
        execute(InstrBuilder.of(OpCodes.HLT).build());
        assertEquals(CpuState.WAITING, cpu.getState());
    }

    // --- bus range errors ---

    @Test
    void memoryRangeErrorLeavesMachineUntouched() {
        // address 0x7FFFFFFF is outside the 64 KiB memory
        cpu.getRegisters().setEax(1);
        MemoryRangeException fault = assertThrows(MemoryRangeException.class,
                () -> execute(InstrBuilder.of(OpCodes.ADD).mode(1).disp(0x7FFFFFFF)
                        .reg(EAX).dirFlag().build()));
        assertTrue(fault.getMessage().contains("7fffffff")
                        || fault.getMessage().contains("2147483647"),
                "message names the offending address: " + fault.getMessage());
        assertEquals(CODE, cpu.getRegisters().getEip(), "eip untouched after range error");
        assertEquals(List.of(), events, "no events after range error");
        assertEquals(1, cpu.getRegisters().getEax(), "eax untouched after range error");
    }

    // --- helpers ---

    /**
     * Loads the instruction at {@link #CODE}, points {@code eip} at it
     * and steps. With no IDT entry and no Java handler the fault fails
     * delivery, cascades to #DF and crashes the machine; the faulting
     * instruction leaves no partial changes.
     */
    private void expectCrash(byte... instruction) {
        load(CODE, instruction);
        cpu.getRegisters().setEip(CODE);
        cpu.step();
        assertEquals(CpuState.CRASHED, cpu.getState(), "undelivered fault crashes");
        assertEquals(CODE, cpu.getRegisters().getEip(), "eip must still point at the "
                + "faulting instruction");
        assertEquals(List.of("state RUNNING -> CRASHED"), events,
                "the only event is the crash");
    }
}