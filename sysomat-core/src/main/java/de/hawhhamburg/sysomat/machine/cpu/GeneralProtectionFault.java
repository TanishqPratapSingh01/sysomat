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
package de.hawhhamburg.sysomat.machine.cpu;

/**
 * General protection fault (#GP, vector 13): a privileged instruction
 * executed in ring 3 or an invalid gate access. The error code is
 * {@code vector * 8 + 2} for IDT-related faults and 0 for privileged
 * instruction violations (AGENTS.md section 4.3); it becomes visible in
 * the trap frame once the fault is delivered.
 */
public class GeneralProtectionFault extends CpuFaultException {

    private static final long serialVersionUID = 1L;

    private final int errorCode;

    /**
     * @param errorCode the error code for the trap frame
     * @param reason a human readable cause
     */
    public GeneralProtectionFault(int errorCode, String reason) {
        super(13, reason);
        this.errorCode = errorCode;
    }

    @Override
    public int getErrorCode() {
        return errorCode;
    }
}