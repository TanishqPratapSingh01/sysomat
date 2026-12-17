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

import de.hawhhamburg.sysomat.machine.MemoryBus;
import de.hawhhamburg.sysomat.machine.MemoryRangeException;

/**
 * A memory bus that serves device registers from their MMIO ranges and
 * everything else from the backing memory (AGENTS.md sections 4.4 and
 * 4.5). This is what makes memory-mapped I/O work for ordinary loads and
 * stores, including ring-3 code that only reaches the console through
 * MMIO.
 *
 * <p>Device accesses are 32-bit and aligned (AGENTS.md section 4.5):
 * byte accesses and unaligned word accesses inside a device range raise
 * a {@link MemoryRangeException} instead of touching a register.</p>
 */
public class DeviceBus implements MemoryBus {

    private final MemoryBus backing;
    private final DeviceSpace deviceSpace;

    /**
     * @param backing     the memory served for all non-device addresses;
     *                    never {@code null}
     * @param deviceSpace the device registry; never {@code null}
     */
    public DeviceBus(MemoryBus backing, DeviceSpace deviceSpace) {
        if (backing == null) {
            throw new IllegalArgumentException("backing memory must not be null");
        }
        if (deviceSpace == null) {
            throw new IllegalArgumentException("device space must not be null");
        }
        this.backing = backing;
        this.deviceSpace = deviceSpace;
    }

    @Override
    public int readByte(int address) {
        if (deviceSpace.isMmioAddress(address)) {
            throw new MemoryRangeException(address, 1);
        }
        return backing.readByte(address);
    }

    @Override
    public int readWord(int address) {
        if (deviceSpace.isMmioAddress(address)) {
            return deviceSpace.readMmio(address);
        }
        return backing.readWord(address);
    }

    @Override
    public void writeByte(int address, int value) {
        if (deviceSpace.isMmioAddress(address)) {
            throw new MemoryRangeException(address, 1);
        }
        backing.writeByte(address, value);
    }

    @Override
    public void writeWord(int address, int value) {
        if (deviceSpace.isMmioAddress(address)) {
            deviceSpace.writeMmio(address, value);
            return;
        }
        backing.writeWord(address, value);
    }
}