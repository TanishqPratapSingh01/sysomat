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
 * executed in ring 3, or an invalid gate access (task T2.1). The error
 * code is 0 for privileged instructions and {@code vector * 8 + 2} for
 * IDT-related faults (AGENTS.md section 4.3); the error code only becomes
 * visible in the trap frame once the IDT exists.
 */
public class GeneralProtectionFault extends CpuFaultException {

    private static final long serialVersionUID = 1L;

    /**
     * @param reason a human readable cause
     */
    public GeneralProtectionFault(String reason) {
        super(13, reason);
    }
}