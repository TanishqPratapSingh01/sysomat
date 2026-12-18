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
package pub.source.sysomat.lang.sysc;

/**
 * A SysC compiler error with source position (task T6.1). Lexer,
 * parser and semantic analysis all report through this exception so
 * the UI can show a message with line and column.
 */
public class SyscException extends Exception {

    private static final long serialVersionUID = 1L;

    /** One-based source line of the error. */
    private final int line;

    /** One-based source column of the error. */
    private final int column;

    /**
     * Creates a new compiler error with source position. The position
     * is appended to the message so that {@link #getMessage()} is
     * self-contained.
     *
     * @param message human-readable error description
     * @param line    one-based source line
     * @param column  one-based source column
     */
    public SyscException(String message, int line, int column) {
        super(message + " (line " + line + ", column " + column + ")");
        this.line = line;
        this.column = column;
    }

    /**
     * The one-based source line of the error.
     *
     * @return the source line
     */
    public int getLine() {
        return line;
    }

    /**
     * The one-based source column of the error.
     *
     * @return the source column
     */
    public int getColumn() {
        return column;
    }
}
