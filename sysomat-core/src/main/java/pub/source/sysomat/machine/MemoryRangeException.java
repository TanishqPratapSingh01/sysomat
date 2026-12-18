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
 * Raised when a memory access addresses bytes outside the physical memory.
 * The access leaves the memory unchanged.
 */
public class MemoryRangeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Start address of the failed access. */
    private final int address;

    /** Number of bytes the failed access wanted to touch. */
    private final int length;

    /**
     * Creates the exception for a memory access that reaches outside the
     * physical memory; the access itself leaves memory unchanged.
     *
     * @param address start address of the failed access
     * @param length  number of bytes the access wanted to touch
     */
    public MemoryRangeException(int address, int length) {
        super("memory access outside physical memory: address=" + address
                + " length=" + length);
        this.address = address;
        this.length = length;
    }

    /**
     * Returns the start address of the failed access.
     *
     * @return the start address of the failed access
     */
    public int getAddress() {
        return address;
    }

    /**
     * Returns the number of bytes the failed access wanted to touch.
     *
     * @return the number of bytes the access wanted to touch
     */
    public int getLength() {
        return length;
    }
}