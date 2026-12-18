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
 * Emitted when a register changes. Writes of the same value emit no
 * event.
 */
public class RegisterWriteEvent implements CpuEvent {

    private final RegisterId register;
    private final int oldValue;
    private final int newValue;

    /**
     * Creates the event.
     *
     * @param register the register that changed
     * @param oldValue the value before the change
     * @param newValue the value after the change
     */
    public RegisterWriteEvent(RegisterId register, int oldValue, int newValue) {
        this.register = register;
        this.oldValue = oldValue;
        this.newValue = newValue;
    }

    /**
     * The kind of this event: {@link Kind#REGISTER_WRITE}.
     *
     * @return the kind of this event
     */
    @Override
    public Kind getKind() {
        return Kind.REGISTER_WRITE;
    }

    /**
     * The register that changed.
     *
     * @return the register that changed
     */
    public RegisterId getRegister() {
        return register;
    }

    /**
     * The value before the change.
     *
     * @return the value before the change
     */
    public int getOldValue() {
        return oldValue;
    }

    /**
     * The value after the change.
     *
     * @return the value after the change
     */
    public int getNewValue() {
        return newValue;
    }

    /**
     * A stable one-line description of this event, used by golden tests
     * and the event list in the UI.
     *
     * @return the description
     */
    @Override
    public String describe() {
        return String.format("reg %s %08X -> %08X", register.name(), oldValue, newValue);
    }
}