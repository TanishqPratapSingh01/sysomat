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
package pub.source.sysomat.machine.cpu;

/**
 * Emitted when an instruction writes a data memory operand, with the
 * changed values (old/new).
 */
public class MemoryWriteEvent implements CpuEvent {

    private final int address;
    private final int size;
    private final int oldValue;
    private final int newValue;

    /**
     * Creates the event.
     *
     * @param address  the operand address
     * @param size     written bytes, 1, 2 or 4
     * @param oldValue the value before the write
     * @param newValue the value after the write
     */
    public MemoryWriteEvent(int address, int size, int oldValue, int newValue) {
        this.address = address;
        this.size = size;
        this.oldValue = oldValue;
        this.newValue = newValue;
    }

    /**
     * The kind of this event: {@link Kind#MEMORY_WRITE}.
     *
     * @return the kind of this event
     */
    @Override
    public Kind getKind() {
        return Kind.MEMORY_WRITE;
    }

    /**
     * The operand address.
     *
     * @return the operand address
     */
    public int getAddress() {
        return address;
    }

    /**
     * The number of written bytes.
     *
     * @return written bytes, 1, 2 or 4
     */
    public int getSize() {
        return size;
    }

    /**
     * The value before the write.
     *
     * @return the value before the write
     */
    public int getOldValue() {
        return oldValue;
    }

    /**
     * The value after the write.
     *
     * @return the value after the write
     */
    public int getNewValue() {
        return newValue;
    }

    /**
     * A stable one-line description of this event, used by golden tests
     * and the event list in the UI.
     *
     * @return the description
     */
    @Override
    public String describe() {
        return String.format("write [%08X] size=%d %08X -> %08X",
                address, size, oldValue, newValue);
    }
}