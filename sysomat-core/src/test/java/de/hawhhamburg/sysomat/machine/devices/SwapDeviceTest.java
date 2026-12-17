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
package de.hawhhamburg.sysomat.machine.devices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.hawhhamburg.sysomat.machine.MemoryRangeException;
import de.hawhhamburg.sysomat.machine.PhysicalMemory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the swap device of task T3.3 (AGENTS.md section
 * 4.5): synchronous page in and page out, the status register and the
 * register geometry.
 */
class SwapDeviceTest {

    private static final int PAGE = SwapDevice.PAGE_SIZE;

    private PhysicalMemory memory;
    private SwapDevice swap;

    @BeforeEach
    void setUp() {
        memory = new PhysicalMemory(64 * 1024);
        swap = new SwapDevice(4, memory);
    }

    @Test
    void pageOutThenPageInRoundTripsThePage() {
        memory.writeWord(0x7000, 0xDEADBEEF);
        memory.writeWord(0x7004, 0x12345678);
        assertEquals(SwapDevice.STATUS_OK, swap.pageOut(2, 0x7000));
        assertEquals(SwapDevice.STATUS_OK, swap.pageIn(2, 0x8000));
        assertEquals(0xDEADBEEF, memory.readWord(0x8000));
        assertEquals(0x12345678, memory.readWord(0x8004));
        assertEquals(SwapDevice.STATUS_OK, swap.getStatus());
    }

    @Test
    void commandRegisterActsSynchronously() {
        memory.writeWord(0x7000, 0x42);
        swap.writeRegister(SwapDevice.REG_FRAME, 0x7000);
        swap.writeRegister(SwapDevice.REG_SLOT, 1);
        swap.writeRegister(SwapDevice.REG_COMMAND, SwapDevice.COMMAND_PAGE_OUT);
        memory.writeWord(0x7000, 0);
        swap.writeRegister(SwapDevice.REG_COMMAND, SwapDevice.COMMAND_PAGE_IN);
        assertEquals(0x42, memory.readWord(0x7000), "the write moved the page");
        assertEquals(SwapDevice.STATUS_OK, swap.readRegister(SwapDevice.REG_STATUS));
    }

    @Test
    void invalidSlotFrameAndCommandAreTypedStatuses() {
        swap.writeRegister(SwapDevice.REG_SLOT, 9);
        swap.writeRegister(SwapDevice.REG_FRAME, 0x7000);
        swap.writeRegister(SwapDevice.REG_COMMAND, SwapDevice.COMMAND_PAGE_IN);
        assertEquals(SwapDevice.STATUS_INVALID_SLOT,
                swap.readRegister(SwapDevice.REG_STATUS));

        swap.writeRegister(SwapDevice.REG_SLOT, 0);
        swap.writeRegister(SwapDevice.REG_FRAME, 0x7001);
        swap.writeRegister(SwapDevice.REG_COMMAND, SwapDevice.COMMAND_PAGE_IN);
        assertEquals(SwapDevice.STATUS_INVALID_FRAME,
                swap.readRegister(SwapDevice.REG_STATUS));

        swap.writeRegister(SwapDevice.REG_COMMAND, 7);
        assertEquals(SwapDevice.STATUS_INVALID_COMMAND,
                swap.readRegister(SwapDevice.REG_STATUS));
    }

    @Test
    void frameOutsideTheRamIsAnInvalidFrame() {
        int status = swap.pageIn(0, 0x40000000);
        assertEquals(SwapDevice.STATUS_INVALID_FRAME, status);
    }

    @Test
    void registerGeometryMatchesTheSpecification() {
        assertEquals(0x70, swap.getPortBase());
        assertEquals(0xF0002000, swap.getMmioBase());
        assertEquals(4, swap.getRegisterCount());
        assertEquals(-1, swap.tick());
        assertEquals(4, swap.getSlotCount());
    }

    @Test
    void statusRegisterIgnoresWrites() {
        swap.writeRegister(SwapDevice.REG_STATUS, 99);
        assertEquals(SwapDevice.STATUS_OK, swap.readRegister(SwapDevice.REG_STATUS));
    }

    @Test
    void invalidConstructionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new SwapDevice(0, memory));
        assertThrows(IllegalArgumentException.class, () -> new SwapDevice(1, null));
    }

    @Test
    void deviceSpaceServesTheSwapRegisters() {
        DeviceSpace space = new DeviceSpace();
        space.addDevice(swap);
        memory.writeWord(0x7000, 0x77);
        space.writeMmio(0xF0002004, 0x7000);
        space.writeMmio(0xF0002000, 3);
        space.writeMmio(0xF0002008, SwapDevice.COMMAND_PAGE_OUT);
        memory.writeWord(0x7000, 0);
        assertEquals(SwapDevice.STATUS_OK, space.readMmio(0xF000200C));
        space.writeMmio(0xF0002004, 0x9000);
        space.writeMmio(0xF0002000, 3);
        space.writeMmio(0xF0002008, SwapDevice.COMMAND_PAGE_IN);
        assertEquals(0x77, memory.readWord(0x9000), "the MMIO path moved the page");
    }

    @Test
    void unreadableRamAddressIsRejectedWithoutACrash() {
        // 64 KiB of memory: frame 0x10000 is the first address outside
        PhysicalMemory small = new PhysicalMemory(64 * 1024);
        SwapDevice device = new SwapDevice(1, small);
        assertEquals(SwapDevice.STATUS_INVALID_FRAME, device.pageOut(0, 0x10000));
        assertThrows(MemoryRangeException.class, () -> small.readWord(0x10000));
    }
}