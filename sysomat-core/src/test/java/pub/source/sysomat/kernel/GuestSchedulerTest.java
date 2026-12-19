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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import pub.source.sysomat.scheduler.Scheduler;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for task T6.6: the {@link GuestScheduler} runs the guest
 * {@code sched_pick} upcall, validates its answer and falls back to the
 * Java scheduler with a reported reason when the upcall fails or the
 * result is invalid (AGENTS.md section 3.3). The fake gateway exercises
 * the validation without a machine.
 */
class GuestSchedulerTest {

    private static final int FUNC = 0xE0000100;

    /** A gateway whose behaviour the test controls. */
    private static final class FakeGateway implements UpcallGateway {
        private int result;
        private UpcallFailedException failure;
        private int calls;
        private int lastCurrentPid = 99;
        private int[] lastReadyPids = new int[0];
        private final List<String> reported = new ArrayList<>();

        @Override
        public int schedPick(int functionAddress, int currentPid,
                int[] readyPids) throws UpcallFailedException {
            calls++;
            lastCurrentPid = currentPid;
            lastReadyPids = readyPids;
            if (failure != null) {
                throw failure;
            }
            return result;
        }

        @Override
        public int pageVictim(int functionAddress, int[] page,
                int[] loadedAt, int[] lastAccess, int[] accessed) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void reportUpcallFallback(String reason) {
            reported.add(reason);
        }
    }

    /** A Java scheduler whose decisions the test observes. */
    private static final class FakeScheduler implements Scheduler {
        private int picks;
        private int result = -7;
        private boolean resetCalled;

        @Override
        public int pick(int currentPid, int[] readyPids) {
            picks++;
            return result;
        }

        @Override
        public void reset() {
            resetCalled = true;
        }
    }

    @Test
    void aReadyPidIsUsedDirectly() {
        FakeGateway gateway = new FakeGateway();
        gateway.result = 2;
        FakeScheduler fallback = new FakeScheduler();
        GuestScheduler scheduler = new GuestScheduler(gateway, fallback, FUNC);

        assertEquals(2, scheduler.pick(1, new int[] {1, 2, 3}));
        assertEquals(0, fallback.picks, "the guest decided");
        assertTrue(gateway.reported.isEmpty());
    }

    @Test
    void theFallbackIsExposedForRemoval() {
        FakeGateway gateway = new FakeGateway();
        FakeScheduler fallback = new FakeScheduler();
        GuestScheduler scheduler = new GuestScheduler(gateway, fallback, FUNC);

        assertSame(fallback, scheduler.getFallback(),
                "the UI restores the fallback when removing the module");
    }

    @Test
    void theRunningPidAndMinusOneAreAllowed() {
        FakeGateway gateway = new FakeGateway();
        FakeScheduler fallback = new FakeScheduler();
        GuestScheduler scheduler = new GuestScheduler(gateway, fallback, FUNC);

        gateway.result = 4;
        assertEquals(4, scheduler.pick(4, new int[] {1, 2}),
                "keeping the running process is a valid decision");
        gateway.result = -1;
        assertEquals(-1, scheduler.pick(4, new int[] {1, 2}),
                "no ready process is a valid decision");
        assertEquals(0, fallback.picks);
        assertTrue(gateway.reported.isEmpty());
    }

    @Test
    void theGuestSeesTheCurrentPidAndTheReadyList() {
        FakeGateway gateway = new FakeGateway();
        gateway.result = -1;
        GuestScheduler scheduler = new GuestScheduler(gateway,
                new FakeScheduler(), FUNC);
        int[] ready = {5, 6};

        scheduler.pick(3, ready);
        assertEquals(3, gateway.lastCurrentPid);
        assertArrayEquals(ready, gateway.lastReadyPids);
    }

    @Test
    void anInvalidResultFallsBackWithAReport() {
        FakeGateway gateway = new FakeGateway();
        gateway.result = 99;
        FakeScheduler fallback = new FakeScheduler();
        GuestScheduler scheduler = new GuestScheduler(gateway, fallback, FUNC);

        assertEquals(-7, scheduler.pick(1, new int[] {1, 2}));
        assertEquals(1, fallback.picks);
        assertEquals(List.of("invalid sched_pick result: 99"),
                gateway.reported);
    }

    @Test
    void anUpcallExceptionFallsBackWithAReport() {
        FakeGateway gateway = new FakeGateway();
        gateway.failure = new UpcallFailedException(
                UpcallFailedException.Reason.GUEST_EXCEPTION, 14);
        FakeScheduler fallback = new FakeScheduler();
        GuestScheduler scheduler = new GuestScheduler(gateway, fallback, FUNC);

        assertEquals(-7, scheduler.pick(1, new int[] {1, 2}));
        assertEquals(1, fallback.picks);
        assertEquals(
                List.of("sched_pick upcall failed: GUEST_EXCEPTION"
                        + " (vector 14)"),
                gateway.reported);
    }

    @Test
    void aBudgetOverrunFallsBackWithAReport() {
        FakeGateway gateway = new FakeGateway();
        gateway.failure = new UpcallFailedException(
                UpcallFailedException.Reason.BUDGET_EXCEEDED);
        FakeScheduler fallback = new FakeScheduler();
        GuestScheduler scheduler = new GuestScheduler(gateway, fallback, FUNC);

        scheduler.pick(1, new int[] {1, 2});
        assertEquals(1, fallback.picks);
        assertEquals(
                List.of("sched_pick upcall failed: BUDGET_EXCEEDED"),
                gateway.reported);
    }

    @Test
    void withoutAFunctionAddressTheFallbackDecidesAlone() {
        FakeGateway gateway = new FakeGateway();
        FakeScheduler fallback = new FakeScheduler();
        GuestScheduler scheduler = new GuestScheduler(gateway, fallback, -1);

        assertEquals(-7, scheduler.pick(1, new int[] {1, 2}));
        assertEquals(0, gateway.calls, "the guest was never asked");
        assertEquals(1, fallback.picks);
        assertTrue(gateway.reported.isEmpty());
    }

    @Test
    void settingTheFunctionAddressEnablesTheGuest() {
        FakeGateway gateway = new FakeGateway();
        gateway.result = 2;
        GuestScheduler scheduler = new GuestScheduler(gateway,
                new FakeScheduler(), -1);

        scheduler.pick(1, new int[] {1, 2});
        assertEquals(0, gateway.calls);
        scheduler.setFunctionAddress(FUNC);
        assertEquals(2, scheduler.pick(1, new int[] {1, 2}));
        assertEquals(1, gateway.calls);
    }

    @Test
    void resetReachesTheFallback() {
        FakeScheduler fallback = new FakeScheduler();
        GuestScheduler scheduler = new GuestScheduler(new FakeGateway(),
                fallback, FUNC);

        scheduler.reset();
        assertTrue(fallback.resetCalled);
    }

    @Test
    void nullArgumentsAreRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> new GuestScheduler(null, new FakeScheduler(), FUNC));
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> new GuestScheduler(new FakeGateway(), null, FUNC));
    }
}