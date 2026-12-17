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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class Edu32CpuTest {

    @Test
    void exposesARegisterFileAndRunningState() {
        Cpu cpu = new Edu32Cpu();
        assertNotNull(cpu.getRegisters());
        assertEquals(CpuState.RUNNING, cpu.getState());
    }

    @Test
    void registerFileIsTheLiveObject() {
        Edu32Cpu cpu = new Edu32Cpu();
        assertSame(cpu.getRegisters(), cpu.getRegisters());
        cpu.getRegisters().setEax(7);
        assertEquals(7, cpu.getRegisters().getEax());
    }

    @Test
    void resetRestoresPowerOnState() {
        Edu32Cpu cpu = new Edu32Cpu();
        cpu.getRegisters().setEax(0xDEADBEEF);
        cpu.getRegisters().setCpl(3);

        cpu.reset();

        assertEquals(0, cpu.getRegisters().getEax());
        assertEquals(0, cpu.getRegisters().getCpl());
        assertEquals(CpuState.RUNNING, cpu.getState());
    }
}