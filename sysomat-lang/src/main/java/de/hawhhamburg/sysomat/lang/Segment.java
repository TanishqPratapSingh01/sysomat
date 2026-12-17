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
package de.hawhhamburg.sysomat.lang;

/**
 * One segment of an assembled program: named bytes at a virtual
 * address with permission flags (AGENTS.md section 5, binary format
 * segment list).
 */
public final class Segment {

    /** The segment may be written. */
    public static final int FLAG_WRITABLE = 1;
    /** The segment holds executable code. */
    public static final int FLAG_EXECUTABLE = 2;

    private final String name;
    private final int virtualAddress;
    private final int flags;
    private final byte[] data;

    /**
     * @param name the section name, {@code .text} or {@code .data}
     * @param virtualAddress the virtual address of the first byte
     * @param flags bit combination of {@link #FLAG_WRITABLE} and
     *            {@link #FLAG_EXECUTABLE}
     * @param data the segment bytes; the array is copied
     * @throws IllegalArgumentException if the name or address is invalid
     */
    public Segment(String name, int virtualAddress, int flags, byte[] data) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("segment name must not be empty");
        }
        if (virtualAddress < 0) {
            throw new IllegalArgumentException(
                    "virtual address must not be negative: " + virtualAddress);
        }
        if (data == null) {
            throw new IllegalArgumentException("segment data must not be null");
        }
        this.name = name;
        this.virtualAddress = virtualAddress;
        this.flags = flags;
        this.data = data.clone();
    }

    /** @return the section name */
    public String getName() {
        return name;
    }

    /** @return the virtual address of the first byte */
    public int getVirtualAddress() {
        return virtualAddress;
    }

    /** @return the permission flags */
    public int getFlags() {
        return flags;
    }

    /** @return a copy of the segment bytes */
    public byte[] getData() {
        return data.clone();
    }

    /** @return the size of the segment in bytes */
    public int getSize() {
        return data.length;
    }
}