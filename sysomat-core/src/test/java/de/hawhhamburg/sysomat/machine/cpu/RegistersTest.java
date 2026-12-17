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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RegistersTest {

    @Test
    void freshRegistersAreZeroWithCpl0() {
        Registers registers = new Registers();
        assertEquals(0, registers.getEax());
        assertEquals(0, registers.getEbx());
        assertEquals(0, registers.getEcx());
        assertEquals(0, registers.getEdx());
        assertEquals(0, registers.getEbp());
        assertEquals(0, registers.getEsp());
        assertEquals(0, registers.getEip());
        assertEquals(0, registers.getEflags());
        assertEquals(0, registers.getCr0());
        assertEquals(0, registers.getCr2());
        assertEquals(0, registers.getCr3());
        assertEquals(0, registers.getIdtr());
        assertEquals(0, registers.getKsp());
        assertEquals(0, registers.getCpl());
    }

    @Test
    void gprRoundTrip() {
        Registers registers = new Registers();
        registers.setEax(0x11111111);
        registers.setEbx(0x22222222);
        registers.setEcx(0x33333333);
        registers.setEdx(0x44444444);
        registers.setEbp(0x55555555);
        registers.setEsp(0x66666666);
        registers.setEip(0x77777777);
        assertEquals(0x11111111, registers.getEax());
        assertEquals(0x22222222, registers.getEbx());
        assertEquals(0x33333333, registers.getEcx());
        assertEquals(0x44444444, registers.getEdx());
        assertEquals(0x55555555, registers.getEbp());
        assertEquals(0x66666666, registers.getEsp());
        assertEquals(0x77777777, registers.getEip());
    }

    @Test
    void controlRegistersRoundTrip() {
        Registers registers = new Registers();
        registers.setCr0(Registers.CR0_PG);
        registers.setCr2(0xBFFFF000);
        registers.setCr3(0x00400000);
        registers.setIdtr(0xC0002000);
        registers.setKsp(0xC0008000);
        assertTrue((registers.getCr0() & Registers.CR0_PG) != 0);
        assertEquals(0xBFFFF000, registers.getCr2());
        assertEquals(0x00400000, registers.getCr3());
        assertEquals(0xC0002000, registers.getIdtr());
        assertEquals(0xC0008000, registers.getKsp());
    }

    @Test
    void lowByteAliasesReadAndPreserveUpperBits() {
        Registers registers = new Registers();
        registers.setEax(0x11223344);
        registers.setEbx(0xAABBCCDD);
        registers.setEcx(0x12345678);
        registers.setEdx(0x9FEDCBA9);

        assertEquals(0x44, registers.getAl());
        assertEquals(0xDD, registers.getBl());
        assertEquals(0x78, registers.getCl());
        assertEquals(0xA9, registers.getDl());

        registers.setAl(0xAB);
        registers.setBl(0x01);
        registers.setCl(0xFE);
        registers.setDl(0x00);

        assertEquals(0x112233AB, registers.getEax());
        assertEquals(0xAABBCC01, registers.getEbx());
        assertEquals(0x123456FE, registers.getEcx());
        assertEquals(0x9FEDCB00, registers.getEdx());
    }

    @Test
    void lowByteAliasTruncatesTo8Bits() {
        Registers registers = new Registers();
        registers.setEax(0);
        registers.setAl(0x1AB);
        assertEquals(0xAB, registers.getAl());
        assertEquals(0xAB, registers.getEax());
    }

    @Test
    void flagsCanBeSetAndClearedIndependently() {
        Registers registers = new Registers();
        registers.setFlag(Registers.FLAG_CF, true);
        assertTrue(registers.getFlag(Registers.FLAG_CF));
        assertFalse(registers.getFlag(Registers.FLAG_ZF));

        registers.setFlag(Registers.FLAG_ZF, true);
        registers.setFlag(Registers.FLAG_SF, true);
        registers.setFlag(Registers.FLAG_IF, true);
        registers.setFlag(Registers.FLAG_OF, true);
        assertTrue(registers.getFlag(Registers.FLAG_CF));
        assertTrue(registers.getFlag(Registers.FLAG_ZF));
        assertTrue(registers.getFlag(Registers.FLAG_SF));
        assertTrue(registers.getFlag(Registers.FLAG_IF));
        assertTrue(registers.getFlag(Registers.FLAG_OF));

        registers.setFlag(Registers.FLAG_ZF, false);
        assertFalse(registers.getFlag(Registers.FLAG_ZF));
        assertTrue(registers.getFlag(Registers.FLAG_CF), "other flags stay untouched");
    }

    @Test
    void flagBitPositionsMatchTheSpec() {
        assertEquals(1 << 0, Registers.FLAG_CF);
        assertEquals(1 << 6, Registers.FLAG_ZF);
        assertEquals(1 << 7, Registers.FLAG_SF);
        assertEquals(1 << 9, Registers.FLAG_IF);
        assertEquals(1 << 11, Registers.FLAG_OF);
        assertEquals(1 << 31, Registers.CR0_PG);
    }

    @Test
    void rawEflagsRoundTrip() {
        Registers registers = new Registers();
        registers.setEflags(Registers.FLAG_CF | Registers.FLAG_IF);
        assertEquals(Registers.FLAG_CF | Registers.FLAG_IF, registers.getEflags());
        assertTrue(registers.getFlag(Registers.FLAG_IF));
    }

    @Test
    void unknownFlagBitIsRejected() {
        Registers registers = new Registers();
        assertThrows(IllegalArgumentException.class, () -> registers.getFlag(1 << 3));
        assertThrows(IllegalArgumentException.class, () -> registers.setFlag(1 << 20, true));
    }

    @Test
    void cplAcceptsOnly0And3() {
        Registers registers = new Registers();
        registers.setCpl(3);
        assertEquals(3, registers.getCpl());
        registers.setCpl(0);
        assertEquals(0, registers.getCpl());
        assertThrows(IllegalArgumentException.class, () -> registers.setCpl(1));
        assertThrows(IllegalArgumentException.class, () -> registers.setCpl(2));
        assertThrows(IllegalArgumentException.class, () -> registers.setCpl(-1));
    }

    @Test
    void resetClearsEverything() {
        Registers registers = new Registers();
        registers.setEax(0xDEADBEEF);
        registers.setCpl(3);
        registers.setFlag(Registers.FLAG_IF, true);
        registers.setCr0(Registers.CR0_PG);

        registers.reset();

        assertEquals(0, registers.getEax());
        assertEquals(0, registers.getCpl());
        assertFalse(registers.getFlag(Registers.FLAG_IF));
        assertEquals(0, registers.getCr0());
    }

    @Test
    void serializationRoundTrip() {
        Registers registers = new Registers();
        registers.setEax(0x01020304);
        registers.setEbx(0x11111111);
        registers.setEcx(-1);
        registers.setEdx(0x7FFFFFFF);
        registers.setEbp(0x400000);
        registers.setEsp(0xBFFFF000);
        registers.setEip(0x00400010);
        registers.setEflags(Registers.FLAG_CF | Registers.FLAG_OF | Registers.FLAG_IF);
        registers.setCr0(Registers.CR0_PG);
        registers.setCr2(0x00401234);
        registers.setCr3(0xC0001000);
        registers.setIdtr(0xC0002000);
        registers.setKsp(0xC0008000);
        registers.setCpl(3);

        byte[] serialized = registers.toBytes();
        assertEquals(Registers.SERIAL_SIZE, serialized.length);

        Registers restored = Registers.fromBytes(serialized);
        assertEquals(registers.getEax(), restored.getEax());
        assertEquals(registers.getEbx(), restored.getEbx());
        assertEquals(registers.getEcx(), restored.getEcx());
        assertEquals(registers.getEdx(), restored.getEdx());
        assertEquals(registers.getEbp(), restored.getEbp());
        assertEquals(registers.getEsp(), restored.getEsp());
        assertEquals(registers.getEip(), restored.getEip());
        assertEquals(registers.getEflags(), restored.getEflags());
        assertEquals(registers.getCr0(), restored.getCr0());
        assertEquals(registers.getCr2(), restored.getCr2());
        assertEquals(registers.getCr3(), restored.getCr3());
        assertEquals(registers.getIdtr(), restored.getIdtr());
        assertEquals(registers.getKsp(), restored.getKsp());
        assertEquals(registers.getCpl(), restored.getCpl());
    }

    @Test
    void serializationIsLittleEndian() {
        Registers registers = new Registers();
        registers.setEax(0x11223344);
        byte[] serialized = registers.toBytes();
        // magic and version come first, then eax at offset 8
        assertEquals(0x44, serialized[8] & 0xFF);
        assertEquals(0x33, serialized[9] & 0xFF);
        assertEquals(0x22, serialized[10] & 0xFF);
        assertEquals(0x11, serialized[11] & 0xFF);
    }

    @Test
    void serializationRejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () -> Registers.fromBytes(null));
        assertThrows(IllegalArgumentException.class, () -> Registers.fromBytes(new byte[10]));
        byte[] wrongMagic = new Registers().toBytes();
        wrongMagic[0] = 0;
        assertThrows(IllegalArgumentException.class, () -> Registers.fromBytes(wrongMagic));
        byte[] wrongVersion = new Registers().toBytes();
        wrongVersion[7] = 99;
        assertThrows(IllegalArgumentException.class, () -> Registers.fromBytes(wrongVersion));
    }

    @Test
    void serializationRejectsInvalidCpl() {
        byte[] data = new Registers().toBytes();
        // cpl is the last field; write an invalid value
        int offset = Registers.SERIAL_SIZE - 4;
        data[offset] = 2;
        assertThrows(IllegalArgumentException.class, () -> Registers.fromBytes(data));
    }

    @Test
    void serializedFormIsStableForTheSameState() {
        Registers first = new Registers();
        first.setEax(42);
        first.setCpl(3);
        Registers second = new Registers();
        second.setEax(42);
        second.setCpl(3);
        assertArrayEquals(first.toBytes(), second.toBytes());
    }
}