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
package pub.source.sysomat.kernel;

/**
 * A {@link VictimSelector} could not choose: the guest upcall failed or
 * returned an invalid index. The {@link PageFaultHandler} catches it,
 * evicts its own oldest candidate instead and records the reason as the
 * fallback event (AGENTS.md section 3.3, task T6.6).
 */
public class VictimSelectorException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception with a one-line reason.
     *
     * @param message why the selection failed, one line
     */
    public VictimSelectorException(String message) {
        super(message);
    }
}