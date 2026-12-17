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
 * Emitted when an instruction reads a data memory operand. Instruction
 * fetches do not emit events.
 */
public class MemoryReadEvent implements CpuEvent {

    private final int address;
    private final int size;
    private final int value;

    /**
     * @param address the operand address
     * @param size    accessed bytes, 1, 2 or 4
     * @param value   the value that was read
     */
    public MemoryReadEvent(int address, int size, int value) {
        this.address = address;
        this.size = size;
        this.value = value;
    }

    @Override
    public Kind getKind() {
        return Kind.MEMORY_READ;
    }

    /**
     * @return the operand address
     */
    public int getAddress() {
        return address;
    }

    /**
     * @return accessed bytes, 1, 2 or 4
     */
    public int getSize() {
        return size;
    }

    /**
     * @return the value that was read
     */
    public int getValue() {
        return value;
    }

    @Override
    public String describe() {
        return String.format("read [%08X] size=%d value=%08X", address, size, value);
    }
}