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

import org.junit.jupiter.api.Test;

/**
 * Golden tests for the transfer instructions of task T1.3: every test
 * compares the event sequence (with old and new values) and the final
 * machine state against the expected result.
 */
class TransferGoldenTest extends GoldenTestBase {

    private static final int EAX = 0;
    private static final int EBX = 1;
    private static final int ECX = 2;
    private static final int EDX = 3;
    private static final int AL = 8;
    private static final int BL = 9;

    @Test
    void movRegisterFromImmediate() {
        execute(InstrBuilder.of(OpCodes.MOV_R_RM).reg(EAX).immFlag().imm(0x1234).build());
        assertEquals(0x1234, cpu.getRegisters().getEax());
        assertEvents("reg EAX 00000000 -> 00001234", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movRegisterFromMemory() {
        memory.writeWord(DATA, 0xAABBCCDD);
        cpu.getRegisters().setEbx(DATA);
        execute(InstrBuilder.of(OpCodes.MOV_R_RM).reg(EAX).mode(2).base(EBX).build());
        assertEquals(0xAABBCCDD, cpu.getRegisters().getEax());
        assertEvents("read [00002000] size=4 value=AABBCCDD",
                "reg EAX 00000000 -> AABBCCDD", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movMemoryFromRegister() {
        cpu.getRegisters().setEbx(DATA);
        cpu.getRegisters().setEcx(0x11223344);
        execute(InstrBuilder.of(OpCodes.MOV_RM_R).mode(2).base(EBX).reg(ECX).build());
        assertEquals(0x11223344, memory.readWord(DATA));
        assertEvents("write [00002000] size=4 00000000 -> 11223344",
                "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movMemoryFromRegisterAbsoluteMode() {
        cpu.getRegisters().setEcx(0x55);
        execute(InstrBuilder.of(OpCodes.MOV_RM_R).mode(1).disp(DATA).reg(ECX).build());
        assertEquals(0x55, memory.readWord(DATA));
        assertEvents("write [00002000] size=4 00000000 -> 00000055",
                "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movRegisterToRegister() {
        cpu.getRegisters().setEcx(7);
        execute(InstrBuilder.of(OpCodes.MOV_RM_R).mode(0).base(EBX).reg(ECX).build());
        assertEquals(7, cpu.getRegisters().getEbx());
        assertEvents("reg EBX 00000000 -> 00000007", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movMemoryFromImmediate() {
        cpu.getRegisters().setEbx(DATA);
        execute(InstrBuilder.of(OpCodes.MOV_RM_R).mode(2).base(EBX).immFlag().imm(0xDEAD).build());
        assertEquals(0xDEAD, memory.readWord(DATA));
        assertEvents("write [00002000] size=4 00000000 -> 0000DEAD",
                "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movMemoryFromAl() {
        cpu.getRegisters().setEbx(DATA);
        cpu.getRegisters().setEax(0x11223344);
        execute(InstrBuilder.of(OpCodes.MOV_RM_R).mode(2).base(EBX).reg(AL).build());
        assertEquals(0x44, memory.readByte(DATA));
        assertEquals(0, memory.readByte(DATA + 1), "neighbouring byte untouched");
        assertEvents("write [00002000] size=1 00000000 -> 00000044",
                "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movzxFromMemoryByte() {
        memory.writeByte(DATA, 0x56);
        cpu.getRegisters().setEbx(DATA);
        execute(InstrBuilder.of(OpCodes.MOVZX).reg(EAX).width(8).mode(2).base(EBX).build());
        assertEquals(0x56, cpu.getRegisters().getEax());
        assertEvents("read [00002000] size=1 value=00000056",
                "reg EAX 00000000 -> 00000056", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movzxFromMemoryWord() {
        memory.writeWord(DATA, 0x12345678);
        cpu.getRegisters().setEbx(DATA);
        execute(InstrBuilder.of(OpCodes.MOVZX).reg(EAX).width(16).mode(2).base(EBX).build());
        assertEquals(0x5678, cpu.getRegisters().getEax());
        assertEvents("read [00002000] size=2 value=00005678",
                "reg EAX 00000000 -> 00005678", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movzxFromEightBitRegister() {
        cpu.getRegisters().setEbx(0x12345633);
        execute(InstrBuilder.of(OpCodes.MOVZX).reg(EAX).width(8).mode(0).base(BL).build());
        assertEquals(0x33, cpu.getRegisters().getEax());
        assertEvents("reg EAX 00000000 -> 00000033", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movzxFromFullRegisterTakesLowByte() {
        cpu.getRegisters().setEbx(0x12345678);
        execute(InstrBuilder.of(OpCodes.MOVZX).reg(EAX).width(8).mode(0).base(EBX).build());
        assertEquals(0x78, cpu.getRegisters().getEax());
        assertEvents("reg EAX 00000000 -> 00000078", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movsxFromMemoryByteSignExtends() {
        memory.writeByte(DATA, 0x80);
        cpu.getRegisters().setEbx(DATA);
        execute(InstrBuilder.of(OpCodes.MOVSX).reg(EAX).width(8).mode(2).base(EBX).build());
        assertEquals(0xFFFFFF80, cpu.getRegisters().getEax());
        assertEvents("read [00002000] size=1 value=00000080",
                "reg EAX 00000000 -> FFFFFF80", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movsxFromMemoryWordSignExtends() {
        memory.writeWord(DATA, 0x00008000);
        cpu.getRegisters().setEbx(DATA);
        execute(InstrBuilder.of(OpCodes.MOVSX).reg(EAX).width(16).mode(2).base(EBX).build());
        assertEquals(0xFFFF8000, cpu.getRegisters().getEax());
        assertEvents("read [00002000] size=2 value=00008000",
                "reg EAX 00000000 -> FFFF8000", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void leaBaseIndexScaleDisp() {
        cpu.getRegisters().setEbx(0x100);
        cpu.getRegisters().setEcx(0x20);
        execute(InstrBuilder.of(OpCodes.LEA).reg(EAX).mode(4).base(EBX).index(ECX)
                .scale(4).disp(8).build());
        assertEquals(0x100 + 0x20 * 4 + 8, cpu.getRegisters().getEax());
        assertEvents("reg EAX 00000000 -> 00000188", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void leaBaseDisp() {
        cpu.getRegisters().setEbx(0x1000);
        execute(InstrBuilder.of(OpCodes.LEA).reg(EAX).mode(3).base(EBX).disp(0x10).build());
        assertEquals(0x1010, cpu.getRegisters().getEax());
        assertEvents("reg EAX 00000000 -> 00001010", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void leaAbsolute() {
        execute(InstrBuilder.of(OpCodes.LEA).reg(EAX).mode(1).disp(0x3000).build());
        assertEquals(0x3000, cpu.getRegisters().getEax());
        assertEvents("reg EAX 00000000 -> 00003000", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void xchgRegisterRegister() {
        cpu.getRegisters().setEax(1);
        cpu.getRegisters().setEbx(2);
        execute(InstrBuilder.of(OpCodes.XCHG).reg(EAX).mode(0).base(EBX).build());
        assertEquals(2, cpu.getRegisters().getEax());
        assertEquals(1, cpu.getRegisters().getEbx());
        assertEvents("reg EAX 00000001 -> 00000002", "reg EBX 00000002 -> 00000001",
                "reg EIP 00001000 -> 00001010");
    }

    @Test
    void xchgRegisterMemory() {
        cpu.getRegisters().setEax(0xAA);
        memory.writeWord(DATA, 0xBB);
        cpu.getRegisters().setEbx(DATA);
        execute(InstrBuilder.of(OpCodes.XCHG).reg(EAX).mode(2).base(EBX).build());
        assertEquals(0xBB, cpu.getRegisters().getEax());
        assertEquals(0xAA, memory.readWord(DATA));
        assertEvents("read [00002000] size=4 value=000000BB",
                "write [00002000] size=4 000000BB -> 000000AA",
                "reg EAX 000000AA -> 000000BB", "reg EIP 00001000 -> 00001010");
    }

    @Test
    void movSameValueEmitsNoRegisterEvent() {
        cpu.getRegisters().setEax(9);
        execute(InstrBuilder.of(OpCodes.MOV_R_RM).reg(EAX).immFlag().imm(9).build());
        assertEquals(9, cpu.getRegisters().getEax());
        assertEvents("reg EIP 00001000 -> 00001010");
    }
}