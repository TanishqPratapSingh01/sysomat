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
package de.hawhhamburg.sysomat.machine.devices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for the timer device of task T2.2 (AGENTS.md section 4.5).
 */
class TimerDeviceTest {

    @Test
    void exposesItsRegisterLayout() {
        TimerDevice timer = new TimerDevice();
        assertEquals(0x40, timer.getPortBase());
        assertEquals(0xF0000000, timer.getMmioBase());
        assertEquals(3, timer.getRegisterCount());
    }

    @Test
    void reloadSetsReloadAndCounter() {
        TimerDevice timer = new TimerDevice();
        timer.setReload(5);
        assertEquals(5, timer.getReload());
        timer.setEnabled(true);
        assertEquals(5, timer.getTicksUntilInterrupt(),
                "the counter starts at the reload value");
    }

    @Test
    void countsDownAndFiresEveryReloadTicks() {
        TimerDevice timer = new TimerDevice();
        timer.setReload(3);
        timer.setEnabled(true);
        assertEquals(-1, timer.tick());
        assertEquals(2, timer.getTicksUntilInterrupt());
        assertEquals(-1, timer.tick());
        assertEquals(1, timer.getTicksUntilInterrupt());
        assertEquals(TimerDevice.INTERRUPT_VECTOR, timer.tick(),
                "the third tick fires");
        assertEquals(3, timer.getTicksUntilInterrupt(),
                "the counter reloads after firing");
        assertEquals(-1, timer.tick());
        assertEquals(-1, timer.tick());
        assertEquals(TimerDevice.INTERRUPT_VECTOR, timer.tick(),
                "the next period fires three ticks later");
    }

    @Test
    void disabledTimerDoesNotTick() {
        TimerDevice timer = new TimerDevice();
        timer.setReload(2);
        timer.setEnabled(false);
        assertEquals(-1, timer.getTicksUntilInterrupt(),
                "a disabled timer has no due time");
        assertEquals(-1, timer.tick());
        assertEquals(-1, timer.tick());
        timer.setEnabled(true);
        assertEquals(2, timer.getTicksUntilInterrupt(),
                "disabling kept the counter");
    }

    @Test
    void controlRegisterUsesBit0() {
        TimerDevice timer = new TimerDevice();
        timer.writeRegister(TimerDevice.REG_CONTROL, TimerDevice.CONTROL_ENABLE);
        assertTrue(timer.isEnabled());
        assertEquals(TimerDevice.CONTROL_ENABLE,
                timer.readRegister(TimerDevice.REG_CONTROL));
        timer.writeRegister(TimerDevice.REG_CONTROL, 0);
        assertFalse(timer.isEnabled());
        assertEquals(0, timer.readRegister(TimerDevice.REG_CONTROL));
    }

    @Test
    void remainingRegisterIsReadOnly() {
        TimerDevice timer = new TimerDevice();
        timer.setReload(4);
        timer.setEnabled(true);
        timer.tick();
        timer.writeRegister(TimerDevice.REG_REMAINING, 99);
        assertEquals(3, timer.readRegister(TimerDevice.REG_REMAINING),
                "the write is ignored");
    }

    @Test
    void writingReloadStartsANewPeriod() {
        TimerDevice timer = new TimerDevice();
        timer.setReload(10);
        timer.setEnabled(true);
        timer.tick();
        timer.writeRegister(TimerDevice.REG_RELOAD, 6);
        assertEquals(6, timer.getReload());
        assertEquals(6, timer.getTicksUntilInterrupt(),
                "the counter loads with the reload value");
    }

    @Test
    void negativeReloadIsRejected() {
        TimerDevice timer = new TimerDevice();
        assertThrows(IllegalArgumentException.class, () -> timer.setReload(-1));
        timer.setReload(3);
        timer.writeRegister(TimerDevice.REG_RELOAD, -1);
        assertEquals(3, timer.getReload(),
                "a negative port write is ignored, the machine never throws");
    }

    @Test
    void zeroReloadFiresEveryTick() {
        TimerDevice timer = new TimerDevice();
        timer.setReload(0);
        timer.setEnabled(true);
        assertEquals(TimerDevice.INTERRUPT_VECTOR, timer.tick());
        assertEquals(TimerDevice.INTERRUPT_VECTOR, timer.tick());
    }

    @Test
    void invalidRegisterIndexIsRejected() {
        TimerDevice timer = new TimerDevice();
        assertThrows(IllegalArgumentException.class, () -> timer.readRegister(3));
        assertThrows(IllegalArgumentException.class,
                () -> timer.writeRegister(3, 1));
    }
}