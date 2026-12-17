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
 * Observes the events of a CPU. Listeners are notified synchronously on
 * the thread that executes instructions and must not modify the machine.
 */
public interface CpuListener {

    /**
     * Called for every state-relevant step.
     *
     * @param event the event with old and new values
     */
    void onCpuEvent(CpuEvent event);
}