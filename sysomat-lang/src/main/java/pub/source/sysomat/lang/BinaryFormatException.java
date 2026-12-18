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
 * Thrown when a binary program image is malformed (AGENTS.md
 * section 5): wrong magic, unsupported version or truncated segment
 * data. It is a {@link RuntimeException} because it reports broken
 * input to {@link BinaryFormat#read(byte[])} rather than a
 * recoverable situation.
 */
public class BinaryFormatException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates a new exception.
     *
     * @param message what is wrong with the image
     */
    public BinaryFormatException(String message) {
        super(message);
    }
}