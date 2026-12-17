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
 * Reports a change of the {@link CpuState}, for example {@code hlt} with
 * interrupts enabled moving the CPU from {@code RUNNING} to
 * {@code WAITING}.
 */
public class StateChangeEvent implements CpuEvent {

    private final CpuState oldState;
    private final CpuState newState;

    /**
     * @param oldState the state before the change
     * @param newState the state after the change
     */
    public StateChangeEvent(CpuState oldState, CpuState newState) {
        this.oldState = oldState;
        this.newState = newState;
    }

    @Override
    public Kind getKind() {
        return Kind.STATE_CHANGE;
    }

    /**
     * @return the state before the change
     */
    public CpuState getOldState() {
        return oldState;
    }

    /**
     * @return the state after the change
     */
    public CpuState getNewState() {
        return newState;
    }

    @Override
    public String describe() {
        return "state " + oldState + " -> " + newState;
    }
}