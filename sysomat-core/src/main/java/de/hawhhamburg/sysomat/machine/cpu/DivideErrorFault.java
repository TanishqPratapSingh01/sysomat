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
 * #DE, divide error (vector 0): divide by zero or quotient overflow in
 * {@code div} or {@code idiv}.
 */
public class DivideErrorFault extends CpuFaultException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the fault for the given operation.
     *
     * @param operation {@code "div"} or {@code "idiv"}
     * @param reason    {@code "divide by zero"} or {@code "quotient overflow"}
     */
    public DivideErrorFault(String operation, String reason) {
        super(0, operation + ": " + reason);
    }
}