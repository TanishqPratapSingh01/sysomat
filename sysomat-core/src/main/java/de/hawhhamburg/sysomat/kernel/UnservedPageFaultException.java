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
package de.hawhhamburg.sysomat.kernel;

/**
 * The typed cause of a page fault the Java page-fault handler cannot
 * serve (task T3.3, AGENTS.md section 3.3). The handler throws this
 * exception out of the machine step; the machine restores the
 * interrupted context first, so the exception carries the full reason
 * instead of leaving an endless retry loop unnoticed.
 */
public class UnservedPageFaultException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Why a fault could not be served. */
    public enum Cause {
        /** The faulting page is not known to the handler. */
        PAGE_NOT_KNOWN,
        /** The page is present; the access violated its protection. */
        PROTECTION_VIOLATION,
        /** The page directory has no entry for the faulting page. */
        DIRECTORY_NOT_PRESENT,
        /** The leaf entry is neither present nor marked swapped. */
        PAGE_NOT_MAPPED,
        /** The page tables disagree with the handler's bookkeeping. */
        STATE_INCONSISTENT,
        /** The pool is empty and no loaded page can be evicted. */
        NO_FREE_FRAMES
    }

    private final Cause cause;
    private final int faultAddress;
    private final int errorCode;

    /**
     * @param cause        the typed reason
     * @param faultAddress the faulting virtual address (cr2)
     * @param errorCode    the #PF error code
     */
    public UnservedPageFaultException(Cause cause, int faultAddress, int errorCode) {
        super("unserved page fault (" + cause + ") at 0x"
                + Integer.toHexString(faultAddress) + ", error code "
                + Integer.toHexString(errorCode));
        this.cause = cause;
        this.faultAddress = faultAddress;
        this.errorCode = errorCode;
    }

    /** @return the typed reason (not the underlying cause of the chain) */
    public Cause getReason() {
        return cause;
    }

    /** @return the faulting virtual address (cr2) */
    public int getFaultAddress() {
        return faultAddress;
    }

    /** @return the #PF error code */
    public int getErrorCode() {
        return errorCode;
    }
}