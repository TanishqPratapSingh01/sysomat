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
 * #UD, invalid opcode (vector 6): invalid opcode, invalid register code,
 * invalid addressing mode or invalid operand combination.
 */
public class InvalidOpcodeFault extends CpuFaultException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the fault.
     *
     * @param reason a human readable cause
     */
    public InvalidOpcodeFault(String reason) {
        super(6, reason);
    }
}