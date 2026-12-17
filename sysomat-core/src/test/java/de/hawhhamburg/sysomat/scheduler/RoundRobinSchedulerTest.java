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
package de.hawhhamburg.sysomat.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for the round-robin policy of task T5.3: rotation after
 * the last pick, wrap-around, exclusion of the running process and an
 * empty ready list.
 */
class RoundRobinSchedulerTest {

    private final RoundRobinScheduler scheduler = new RoundRobinScheduler();

    @Test
    void rotatesThroughTheReadyProcesses() {
        int[] ready = {1, 2, 3};
        assertEquals(1, scheduler.pick(-1, ready));
        assertEquals(2, scheduler.pick(1, ready));
        assertEquals(3, scheduler.pick(2, ready));
        assertEquals(1, scheduler.pick(3, ready), "wraps around");
        assertEquals(2, scheduler.pick(1, ready));
    }

    @Test
    void neverPicksTheRunningProcessWhileAnotherIsReady() {
        // the ready list never contains the running process; the
        // rotation continues after the last pick
        assertEquals(2, scheduler.pick(1, new int[] {2, 3}));
        assertEquals(3, scheduler.pick(2, new int[] {1, 3}));
        assertEquals(1, scheduler.pick(3, new int[] {1, 2}),
                "wraps around to the smallest ready PID");
    }

    @Test
    void keepsTheRunningProcessWhenItIsTheOnlyCandidate() {
        int[] ready = {2};
        assertEquals(2, scheduler.pick(1, ready));
        assertEquals(2, scheduler.pick(2, new int[] {2}),
                "only the running process is ready");
    }

    @Test
    void emptyReadyListPicksNothing() {
        assertEquals(-1, scheduler.pick(-1, new int[0]));
        assertEquals(-1, scheduler.pick(1, new int[0]));
    }

    @Test
    void resetRestartsTheRotation() {
        int[] ready = {1, 2, 3};
        assertEquals(1, scheduler.pick(-1, ready));
        assertEquals(2, scheduler.pick(1, ready));
        scheduler.reset();
        assertEquals(1, scheduler.pick(-1, ready),
                "after the reset the rotation starts over");
    }
}