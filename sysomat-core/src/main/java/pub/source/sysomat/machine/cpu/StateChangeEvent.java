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
 * Reports a change of the {@link CpuState}, for example {@code hlt} with
 * interrupts enabled moving the CPU from {@code RUNNING} to
 * {@code WAITING}.
 */
public class StateChangeEvent implements CpuEvent {

    private final CpuState oldState;
    private final CpuState newState;

    /**
     * Creates the event.
     *
     * @param oldState the state before the change
     * @param newState the state after the change
     */
    public StateChangeEvent(CpuState oldState, CpuState newState) {
        this.oldState = oldState;
        this.newState = newState;
    }

    /**
     * The kind of this event: {@link Kind#STATE_CHANGE}.
     *
     * @return the kind of this event
     */
    @Override
    public Kind getKind() {
        return Kind.STATE_CHANGE;
    }

    /**
     * The state before the change.
     *
     * @return the state before the change
     */
    public CpuState getOldState() {
        return oldState;
    }

    /**
     * The state after the change.
     *
     * @return the state after the change
     */
    public CpuState getNewState() {
        return newState;
    }

    /**
     * A stable one-line description of this event, used by golden tests
     * and the event list in the UI.
     *
     * @return the description
     */
    @Override
    public String describe() {
        return "state " + oldState + " -> " + newState;
    }
}