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
 * Page fault (#PF, vector 14): the MMU could not translate a virtual
 * address or the access violates the page permissions (AGENTS.md section
 * 4.4). The fault carries the error code of section 4.3 (bit 0
 * protection violation, bit 1 write access, bit 2 from ring 3) and the
 * faulting virtual address, which the machine writes to {@code cr2}
 * before delivering the fault.
 */
public class PageFaultException extends CpuFaultException {

    private static final long serialVersionUID = 1L;

    /** The #PF error code stored in the trap frame for this fault. */
    private final int errorCode;

    /** The faulting virtual address loaded into {@code cr2}. */
    private final int faultAddress;

    /**
     * Creates the fault.
     *
     * @param errorCode the #PF error code (bits 0-2, AGENTS.md section
     *            4.3)
     * @param faultAddress the faulting virtual address, for {@code cr2}
     * @param reason a human readable cause
     */
    public PageFaultException(int errorCode, int faultAddress, String reason) {
        super(14, reason);
        this.errorCode = errorCode;
        this.faultAddress = faultAddress;
    }

    /**
     * The #PF error code pushed into the trap frame for this fault.
     *
     * @return the error code
     */
    @Override
    public int getErrorCode() {
        return errorCode;
    }

    /**
     * The faulting virtual address the machine writes to {@code cr2}
     * before delivering the fault.
     *
     * @return the faulting virtual address
     */
    public int getFaultAddress() {
        return faultAddress;
    }
}