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
 * Golden tests for precise CPU faults: #UD for invalid encodings, #DE for
 * division errors and bus range errors. In all cases the machine must stay
 * untouched: no events, {@code eip} still points at the faulting
 * instruction, registers keep their values (see {@code docs/ISA.md}
 * section 4).
 */
class FaultGoldenTest extends GoldenTestBase {

    private static final int EAX = 0;
    private static final int EBX = 1;

    // --- #UD: invalid encodings ---

    @Test
    void unassignedOpcodeIsInvalidOpcode() {
        expectFault(6, InstrBuilder.of(0x03).build());
    }

    @Test
    void highUnassignedOpcodeIsInvalidOpcode() {
        expectFault(6, InstrBuilder.of(0xFF).build());
    }

    @Test
    void invalidRegisterCodeIsInvalidOpcode() {
        expectFault(6, InstrBuilder.of(OpCodes.MOV_R_RM).reg(6).mode(0).base(0).build());
    }

    @Test
    void invalidAddressingModeIsInvalidOpcode() {
        expectFault(6, InstrBuilder.of(OpCodes.MOV_RM_R).mode(5).base(0).build());
    }

    @Test
    void invalidIndexScaleIsInvalidOpcode() {
        expectFault(6, InstrBuilder.of(OpCodes.MOV_RM_R).reg(0).mode(4).base(1)
                .index(2).scale(8).build());
    }

    @Test
    void invalidMoveWidthIsInvalidOpcode() {
        expectFault(6, InstrBuilder.of(OpCodes.MOVZX).reg(0).mode(2).base(1).width(4)
                .build());
    }

    @Test
    void eightBitDestinationIsInvalidOpcode() {
        // reg code 8 = al; a 32-bit instruction may not store into it
        expectFault(6, InstrBuilder.of(OpCodes.MOV_R_RM).reg(8).mode(2).base(1).build());
    }

    // --- #DE: division errors ---

    @Test
    void divideByZeroRaisesDivideError() {
        cpu.getRegisters().setEax(100);
        cpu.getRegisters().setEbx(0);
        CpuFaultException fault = expectFault(0, InstrBuilder.of(OpCodes.DIV).reg(EBX)
                .build());
        assertTrue(fault instanceof DivideErrorFault);
        assertEquals(100, cpu.getRegisters().getEax(), "eax untouched after #DE");
        assertEquals(0, cpu.getRegisters().getEdx(), "edx untouched after #DE");
    }

    @Test
    void idivByZeroRaisesDivideError() {
        cpu.getRegisters().setEax(100);
        cpu.getRegisters().setEbx(0);
        expectFault(0, InstrBuilder.of(OpCodes.IDIV).reg(EBX).build());
    }

    @Test
    void divideQuotientOverflowRaisesDivideError() {
        cpu.getRegisters().setEax(0xFFFFFFFF);
        cpu.getRegisters().setEdx(0xFFFFFFFF);
        cpu.getRegisters().setEbx(1);
        expectFault(0, InstrBuilder.of(OpCodes.DIV).reg(EBX).build());
    }

    @Test
    void idivQuotientOverflowRaisesDivideError() {
        // dividend = 0xFFFFFFFF80000000 = -2147483648; / -1 = 2147483648
        // does not fit into 32 bits
        cpu.getRegisters().setEax(0x80000000);
        cpu.getRegisters().setEdx(0xFFFFFFFF);
        cpu.getRegisters().setEbx(0xFFFFFFFF);
        expectFault(0, InstrBuilder.of(OpCodes.IDIV).reg(EBX).build());
    }

    // --- #GP: privileged instructions in ring 3 ---

    @Test
    void hltInRing3RaisesGeneralProtection() {
        cpu.getRegisters().setCpl(3);
        CpuFaultException fault = expectFault(13, InstrBuilder.of(OpCodes.HLT).build());
        assertTrue(fault instanceof GeneralProtectionFault);
        assertEquals(CpuState.RUNNING, cpu.getState(), "state untouched after #GP");
    }

    @Test
    void cliInRing3RaisesGeneralProtection() {
        cpu.getRegisters().setCpl(3);
        expectFault(13, InstrBuilder.of(OpCodes.CLI).build());
        assertEquals(0, cpu.getRegisters().getEflags(), "eflags untouched after #GP");
    }

    @Test
    void stiInRing3RaisesGeneralProtection() {
        cpu.getRegisters().setCpl(3);
        expectFault(13, InstrBuilder.of(OpCodes.STI).build());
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
     * Loads the instruction at {@link #CODE}, points {@code eip} at it,
     * expects {@link CpuFaultException} with the given vector and checks
     * that the machine is untouched afterwards.
     */
    private CpuFaultException expectFault(int vector, byte... instruction) {
        load(CODE, instruction);
        cpu.getRegisters().setEip(CODE);
        CpuFaultException fault = assertThrows(CpuFaultException.class, cpu::step);
        assertEquals(vector, fault.getVector(), "exception vector");
        assertEquals(CODE, cpu.getRegisters().getEip(), "eip must still point at the "
                + "faulting instruction");
        assertEquals(List.of(), events, "a precise fault emits no events");
        return fault;
    }
}