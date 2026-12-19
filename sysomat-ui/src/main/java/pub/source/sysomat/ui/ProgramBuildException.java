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
package pub.source.sysomat.ui;

/** A source build failure with a displayable source position. */
final class ProgramBuildException extends Exception {

    private static final long serialVersionUID = 1L;

    private final int line;
    private final int column;

    ProgramBuildException(int line, int column, String detail,
            Throwable cause) {
        super(detail, cause);
        this.line = line;
        this.column = column;
    }

    int getLine() {
        return line;
    }

    int getColumn() {
        return column;
    }

    String getDetail() {
        return getMessage();
    }
}
