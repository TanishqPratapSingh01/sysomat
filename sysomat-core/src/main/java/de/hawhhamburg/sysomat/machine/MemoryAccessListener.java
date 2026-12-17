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
package de.hawhhamburg.sysomat.machine;

/**
 * Observes every memory access of a {@link PhysicalMemory}. Listeners are
 * notified synchronously on the thread that performs the access. A listener
 * must not modify the machine.
 */
public interface MemoryAccessListener {

    /**
     * Called after the access has been carried out. Failed accesses (range
     * violations) do not fire this method, because they change nothing.
     *
     * @param event the access with old and new values
     */
    void onMemoryAccess(MemoryAccessEvent event);
}