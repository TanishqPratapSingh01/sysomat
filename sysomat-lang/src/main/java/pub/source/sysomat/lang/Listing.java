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
import java.util.List;

/**
 * The symbolic listing of a program (task T4.1): one
 * {@link ListingLine} per source line or generated line, in assembly
 * order. Every line keeps its source line so the UI can jump between
 * source and machine code.
 */
public final class Listing {

    private final List<ListingLine> lines;

    /**
     * Creates a new listing.
     *
     * @param lines the listing lines, in order; the list is copied
     */
    public Listing(List<ListingLine> lines) {
        if (lines == null) {
            throw new IllegalArgumentException("lines must not be null");
        }
        this.lines = Collections.unmodifiableList(new ArrayList<>(lines));
    }

    /**
     * Creates an empty listing.
     *
     * @return an empty listing
     */
    public static Listing empty() {
        return new Listing(Collections.emptyList());
    }

    /**
     * Returns the lines of this listing.
     *
     * @return the lines, in order
     */
    public List<ListingLine> getLines() {
        return lines;
    }

    /**
     * Returns the number of lines in this listing.
     *
     * @return the number of lines
     */
    public int size() {
        return lines.size();
    }

    /**
     * Returns the line at the given index.
     *
     * @param index the line index
     * @return the line at the index
     * @throws IndexOutOfBoundsException if the index is out of range
     */
    public ListingLine get(int index) {
        return lines.get(index);
    }

    /**
     * Renders the whole listing as one multi-line string.
     *
     * @return the whole listing as one multi-line string
     */
    public String describe() {
        StringBuilder builder = new StringBuilder();
        for (ListingLine line : lines) {
            builder.append(line.describe()).append('\n');
        }
        return builder.toString();
    }
}