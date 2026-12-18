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
package pub.source.sysomat.lang;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The result of the assembler (task T4.1): the segments of a program,
 * the entry address, the symbol table and the symbolic listing.
 */
public final class Program {

    private final List<Segment> segments;
    private final int entryAddress;
    private final Map<String, Integer> symbols;
    private final Listing listing;

    /**
     * Creates a new program.
     *
     * @param segments the program segments, in layout order
     * @param entryAddress the virtual address the machine starts at
     * @param symbols label and constant names to virtual addresses;
     *            the map is copied
     * @param listing the symbolic listing; may be {@code null} for a
     *            program that was read from a binary
     * @throws IllegalArgumentException if the arguments are invalid
     */
    public Program(List<Segment> segments, int entryAddress,
            Map<String, Integer> symbols, Listing listing) {
        if (segments == null || segments.isEmpty()) {
            throw new IllegalArgumentException("a program needs at least one segment");
        }
        this.segments = Collections.unmodifiableList(new ArrayList<>(segments));
        this.entryAddress = entryAddress;
        this.symbols = Collections.unmodifiableMap(new HashMap<>(symbols));
        this.listing = listing;
    }

    /**
     * Returns the segments of the program.
     *
     * @return the segments, in layout order
     */
    public List<Segment> getSegments() {
        return segments;
    }

    /**
     * Returns the address the machine starts executing at.
     *
     * @return the virtual address the machine starts at
     */
    public int getEntryAddress() {
        return entryAddress;
    }

    /**
     * Returns the symbol table of the program.
     *
     * @return the symbol table, an unmodifiable view
     */
    public Map<String, Integer> getSymbols() {
        return symbols;
    }

    /**
     * Returns the symbolic listing of the program.
     *
     * @return the symbolic listing, or {@code null} when the program
     *         was read from a binary
     */
    public Listing getListing() {
        return listing;
    }

    /**
     * Finds a segment of the program by its name.
     *
     * @param name the segment name
     * @return the segment with that name, or {@code null}
     */
    public Segment getSegment(String name) {
        for (Segment segment : segments) {
            if (segment.getName().equals(name)) {
                return segment;
            }
        }
        return null;
    }
}