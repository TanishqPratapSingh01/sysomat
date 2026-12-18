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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import de.hawhhamburg.sysomat.lang.Loader;
import de.hawhhamburg.sysomat.machine.cpu.RegisterId;
import de.hawhhamburg.sysomat.machine.cpu.Registers;

/**
 * Tests for {@link MemoryReader}: the side-effect-free translation,
 * the byte and word reads, the batched read and the guards that turn
 * unmapped or out-of-range addresses into {@code -1} instead of an
 * exception.
 */
class MemoryReaderTest {

    @Test
    @DisplayName("a null loader is refused")
    void nullLoaderRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new MemoryReader(null));
    }

    @Test
    @DisplayName("a mapped code address translates into a frame")
    void mappedTranslates() {
        Loader loader = TestMachines.sampleLoader();
        MemoryReader reader = new MemoryReader(loader);
        int text = reader.translate(Loader.TEXT_VA);
        int next = reader.translate(Loader.TEXT_VA + 0x10);
        assertAll(
                () -> assertNotEquals(MemoryReader.UNMAPPED, text),
                () -> assertEquals(text & ~0xFFF, next & ~0xFFF,
                        "both addresses share the .text page"));
    }

    @Test
    @DisplayName("an unmapped address translates to UNMAPPED")
    void unmappedTranslates() {
        MemoryReader reader = new MemoryReader(TestMachines.sampleLoader());
        assertEquals(MemoryReader.UNMAPPED,
                reader.translate(0x20000000), "far user address");
        assertEquals(MemoryReader.UNMAPPED, reader.readByte(0x20000000));
    }

    @Test
    @DisplayName("reads return the encoded instruction bytes")
    void readsCodeBytes() {
        MemoryReader reader = new MemoryReader(TestMachines.sampleLoader());
        // "mov eax, 10": opcode 0x02, the immediate 10 at byte offset 8
        assertAll(
                () -> assertEquals(0x02, reader.readByte(Loader.TEXT_VA)),
                () -> assertEquals(0x0A,
                        reader.readByte(Loader.TEXT_VA + 8)),
                () -> assertEquals(0x10000002,
                        reader.readWord(Loader.TEXT_VA),
                        "little endian over bytes 02 00 00 10"));
    }

    @Test
    @DisplayName("a batched read returns the encoded bytes")
    void batchedReadReturnsCodeBytes() {
        MemoryReader reader = new MemoryReader(TestMachines.sampleLoader());
        int[] buffer = new int[16];
        reader.readBytes(Loader.TEXT_VA, 16, buffer);
        assertAll(
                () -> assertEquals(0x02, buffer[0], "opcode of mov eax, 10"),
                () -> {
                    for (int value : buffer) {
                        assertTrue(value >= 0, "the .text page is mapped");
                    }
                });
    }

    @Test
    @DisplayName("a batched read marks unmapped bytes with -1")
    void batchedReadMarksUnmapped() {
        MemoryReader reader = new MemoryReader(TestMachines.sampleLoader());
        int[] buffer = new int[8];
        reader.readBytes(0x20000000, 8, buffer);
        for (int value : buffer) {
            assertEquals(-1, value, "nothing is mapped there");
        }
    }

    @Test
    @DisplayName("a batched read crosses a page boundary correctly")
    void batchedReadCrossesPageBoundary() {
        MemoryReader reader = new MemoryReader(TestMachines.sampleLoader());
        int[] buffer = new int[16];
        // 0x400FF8..0x401008 spans the .text and the .data page
        reader.readBytes(Loader.TEXT_VA + 0xFF8, 16, buffer);
        assertAll(
                () -> assertTrue(buffer[0] >= 0, "end of the .text page"),
                () -> assertTrue(buffer[15] >= 0, "start of the .data page"));
    }

    @Test
    @DisplayName("with paging off the translation is the identity")
    void pagingOffIsIdentity() {
        Loader loader = TestMachines.sampleLoader();
        loader.getRegisters().set(RegisterId.CR0, 0);
        MemoryReader reader = new MemoryReader(loader);
        assertAll(
                () -> assertEquals(0x2000, reader.translate(0x2000)),
                () -> assertEquals(MemoryReader.UNMAPPED,
                        reader.translate(Loader.TEXT_VA),
                        "0x400000 lies beyond the 1 MiB of RAM"));
    }

    @Test
    @DisplayName("out-of-range addresses read as -1 without throwing")
    void outOfRangeIsSafe() {
        MemoryReader reader = new MemoryReader(TestMachines.sampleLoader());
        int[] buffer = new int[4];
        assertAll(
                () -> assertEquals(-1, reader.readByte(0xFFFFFFF0)),
                () -> assertDoesNotThrow(() ->
                        reader.readBytes(0xFFFFFFF0, 4, buffer)));
    }

    @Test
    @DisplayName("the reader does not change the machine")
    void readerIsSideEffectFree() {
        Loader loader = TestMachines.sampleLoader();
        Registers before = loader.getRegisters();
        int cr3 = before.getCr3();
        int eflags = before.getEflags();
        MemoryReader reader = new MemoryReader(loader);
        reader.readBytes(Loader.TEXT_VA, 64, new int[64]);
        reader.translate(TestMachines.TOTAL_VA);
        assertAll(
                () -> assertEquals(cr3, loader.getRegisters().getCr3()),
                () -> assertEquals(eflags, loader.getRegisters().getEflags(),
                        "the A/D bits must not be touched"));
    }
}