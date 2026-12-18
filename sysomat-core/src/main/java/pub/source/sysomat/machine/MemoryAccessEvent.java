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
package pub.source.sysomat.machine;

/**
 * One memory access as observed by {@link MemoryAccessListener}s. Following
 * AGENTS.md section 6 the kernel reports state-relevant steps as events
 * with the changed values (old/new), never as state copies.
 *
 * <p>For a {@link Kind#WRITE} event, {@link #getOldValue()} and
 * {@link #getNewValue()} hold the byte or word values before and after the
 * write. For a {@link Kind#READ} event memory does not change, so both
 * fields hold the value that was read.</p>
 */
public final class MemoryAccessEvent {

    /** Whether the access read or wrote memory. */
    public enum Kind {
        /** A read access; both value fields hold the value that was read. */
        READ,
        /** A write access; the value fields hold old and new content. */
        WRITE
    }

    private final Kind kind;
    private final int address;
    private final int size;
    private final int oldValue;
    private final int newValue;

    /**
     * Creates one memory access event with the values before and after
     * the access.
     *
     * @param kind     read or write
     * @param address  start address of the access
     * @param size     accessed bytes, 1 or 4
     * @param oldValue value before the access (for reads: the value read)
     * @param newValue value after the access (for reads: the value read)
     */
    public MemoryAccessEvent(Kind kind, int address, int size, int oldValue, int newValue) {
        this.kind = kind;
        this.address = address;
        this.size = size;
        this.oldValue = oldValue;
        this.newValue = newValue;
    }

    /**
     * Returns whether this event describes a read or a write access.
     *
     * @return read or write
     */
    public Kind getKind() {
        return kind;
    }

    /**
     * Returns the start address of the access.
     *
     * @return start address of the access
     */
    public int getAddress() {
        return address;
    }

    /**
     * Returns the number of accessed bytes.
     *
     * @return accessed bytes, 1 or 4
     */
    public int getSize() {
        return size;
    }

    /**
     * Returns the value before the access; for read events this is the
     * value that was read.
     *
     * @return value before the access; for reads the value that was read
     */
    public int getOldValue() {
        return oldValue;
    }

    /**
     * Returns the value after the access; for read events this is the
     * value that was read.
     *
     * @return value after the access; for reads the value that was read
     */
    public int getNewValue() {
        return newValue;
    }

    /**
     * Returns a single-line representation of the access: kind, address
     * range and the old and new values in hexadecimal.
     *
     * @return the formatted event
     */
    @Override
    public String toString() {
        return kind + " [" + address + ".." + (address + size - 1) + "]"
                + " " + Integer.toHexString(oldValue) + " -> " + Integer.toHexString(newValue);
    }
}