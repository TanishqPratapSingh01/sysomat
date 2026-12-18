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
package pub.source.sysomat.machine.devices;

/**
 * The periodic timer of AGENTS.md section 4.5. It counts instruction
 * ticks: while enabled, every {@link #tick()} decrements the remaining
 * counter; when the counter reaches zero the device fires interrupt
 * vector {@value #INTERRUPT_VECTOR} and reloads the counter from the
 * reload register, so interrupts come every {@code reload} ticks.
 *
 * <p>Registers: {@code 0} reload (instruction ticks per interrupt),
 * {@code 1} control (bit 0 enables the timer), {@code 2} remaining
 * counter, read-only. Writing the reload register also loads the
 * counter, so a new period starts immediately. A reload of zero fires
 * on every tick.</p>
 */
public class TimerDevice implements Device {

    /** The interrupt vector the timer requests when it fires. */
    public static final int INTERRUPT_VECTOR = 32;

    /** Register index of the reload value. */
    public static final int REG_RELOAD = 0;
    /** Register index of the control word (bit 0: enable). */
    public static final int REG_CONTROL = 1;
    /** Register index of the remaining counter (read-only). */
    public static final int REG_REMAINING = 2;

    /** The bit of the control register that enables the timer. */
    public static final int CONTROL_ENABLE = 1;

    private static final int PORT_BASE = 0x40;
    private static final int MMIO_BASE = 0xF0000000;

    private int reload;
    private int counter;
    private boolean enabled;

    /**
     * Creates a disabled timer with reload value and counter set to
     * zero.
     */
    public TimerDevice() {
    }

    /** {@inheritDoc} */
    @Override
    public int getPortBase() {
        return PORT_BASE;
    }

    /** {@inheritDoc} */
    @Override
    public int getMmioBase() {
        return MMIO_BASE;
    }

    /** {@inheritDoc} */
    @Override
    public int getRegisterCount() {
        return 3;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Reading {@link #REG_RELOAD} returns the reload value, reading
     * {@link #REG_CONTROL} returns the enable bit, and reading {@link
     * #REG_REMAINING} returns the raw counter.
     *
     * @throws IllegalArgumentException if the register index is out of
     *         range
     */
    @Override
    public int readRegister(int index) {
        switch (index) {
            case REG_RELOAD:
                return reload;
            case REG_CONTROL:
                return enabled ? CONTROL_ENABLE : 0;
            case REG_REMAINING:
                return counter;
            default:
                throw new IllegalArgumentException(
                        "timer register out of range: " + index);
        }
    }

    /**
     * {@inheritDoc}
     *
     * <p>Writing {@link #REG_RELOAD} loads both the reload value and the
     * counter, so a new period starts immediately (negative values are
     * ignored); writing {@link #REG_CONTROL} sets the enable bit;
     * writing {@link #REG_REMAINING} is ignored (read-only).
     *
     * @throws IllegalArgumentException if the register index is out of
     *         range
     */
    @Override
    public void writeRegister(int index, int value) {
        switch (index) {
            case REG_RELOAD:
                // A negative value from a port write is ignored; the
                // machine never throws because of a guest write.
                if (value >= 0) {
                    setReload(value);
                }
                break;
            case REG_CONTROL:
                enabled = (value & CONTROL_ENABLE) != 0;
                break;
            case REG_REMAINING:
                // read-only, the write is ignored
                break;
            default:
                throw new IllegalArgumentException(
                        "timer register out of range: " + index);
        }
    }

    /** {@inheritDoc} */
    @Override
    public int tick() {
        if (!enabled) {
            return -1;
        }
        counter--;
        if (counter <= 0) {
            counter = reload;
            return INTERRUPT_VECTOR;
        }
        return -1;
    }

    /**
     * The reload value of the timer.
     *
     * @return the reload value, the number of instruction ticks between
     *         two interrupts
     */
    public int getReload() {
        return reload;
    }

    /**
     * Sets the reload value and loads the counter with it, so a new
     * period starts immediately.
     *
     * @param reload the number of instruction ticks between two
     *            interrupts, not negative
     * @throws IllegalArgumentException if the value is negative
     */
    public void setReload(int reload) {
        if (reload < 0) {
            throw new IllegalArgumentException("reload must not be negative: " + reload);
        }
        this.reload = reload;
        this.counter = reload;
    }

    /**
     * Whether the timer is enabled.
     *
     * @return true when the timer counts down on every tick
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Enables or disables the timer. Disabling keeps the counter.
     *
     * @param enabled true to let the timer count down
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * The queryable next due time: the number of further ticks until the
     * next interrupt, or {@code -1} while the timer is disabled.
     *
     * @return the ticks until the next interrupt
     */
    public int getTicksUntilInterrupt() {
        return enabled ? counter : -1;
    }

    /**
     * Sets the remaining counter directly (snapshot restore, task
     * T5.4); the next {@link #tick()} decrements from this value.
     *
     * @param value the counter value to restore
     */
    public void setCounter(int value) {
        counter = value;
    }

    /**
     * The raw counter value.
     *
     * @return the raw counter value, independent of the enabled state
     *         (snapshot save, task T5.4)
     */
    public int getCounter() {
        return counter;
    }
}