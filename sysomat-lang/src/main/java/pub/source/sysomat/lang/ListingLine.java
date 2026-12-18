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

/**
 * One line of a symbolic listing: the generated or echoed text with
 * its virtual address, the machine bytes behind it and the source line
 * it came from (AGENTS.md section 5: every line is traceable back to a
 * source line). Lines that the disassembler produces without source
 * context carry source line {@code -1}.
 */
public final class ListingLine {

    private final int sourceLine;
    private final int address;
    private final String text;
    private final byte[] bytes;

    /**
     * Creates a new listing line.
     *
     * @param sourceLine the 1-based source line, or {@code -1}
     * @param address the virtual address of the line
     * @param text the mnemonic with operands, the directive or the
     *            disassembled form
     * @param bytes the machine bytes of the line, or {@code null} for
     *            lines without bytes (labels, comments)
     */
    public ListingLine(int sourceLine, int address, String text, byte[] bytes) {
        this.sourceLine = sourceLine;
        this.address = address;
        this.text = text;
        this.bytes = bytes == null ? null : bytes.clone();
    }

    /**
     * Returns the source line this listing line belongs to.
     *
     * @return the 1-based source line, or {@code -1}
     */
    public int getSourceLine() {
        return sourceLine;
    }

    /**
     * Returns the virtual address the line was generated at.
     *
     * @return the virtual address of the line
     */
    public int getAddress() {
        return address;
    }

    /**
     * Returns the textual form of the line.
     *
     * @return the textual form of the line
     */
    public String getText() {
        return text;
    }

    /**
     * Returns the machine bytes encoded for this line.
     *
     * @return a copy of the machine bytes, or {@code null}
     */
    public byte[] getBytes() {
        return bytes == null ? null : bytes.clone();
    }

    /**
     * Renders the line as one row of a console listing.
     *
     * @return the line as {@code address: bytes  text ; source line n}
     */
    public String describe() {
        StringBuilder builder = new StringBuilder();
        builder.append(String.format("%08X: ", address));
        if (bytes == null) {
            builder.append("        ");
        } else {
            for (byte b : bytes) {
                builder.append(String.format("%02X ", b & 0xFF));
            }
        }
        builder.append(text);
        if (sourceLine >= 0) {
            builder.append("  ; line ").append(sourceLine);
        }
        return builder.toString();
    }
}