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
package de.hawhhamburg.sysomat.kernel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for task T6.6: the {@link GuestVictimSelector} runs the guest
 * {@code page_victim} upcall and validates its answer — a candidate
 * index, 0 to n-1; anything else becomes a {@link
 * VictimSelectorException}, which the {@link PageFaultHandler} turns
 * into its FIFO fallback plus a reported reason.
 */
class GuestVictimSelectorTest {

    private static final int FUNC = 0xE0000200;

    /** A gateway whose behaviour the test controls. */
    private static final class FakeGateway implements UpcallGateway {
        private int result;
        private UpcallFailedException failure;
        private int calls;
        private int[] lastPage;
        private final List<String> reported = new ArrayList<>();

        @Override
        public int schedPick(int functionAddress, int currentPid,
                int[] readyPids) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int pageVictim(int functionAddress, int[] page,
                int[] loadedAt, int[] lastAccess, int[] accessed)
                throws UpcallFailedException {
            calls++;
            lastPage = page;
            if (failure != null) {
                throw failure;
            }
            return result;
        }

        @Override
        public void reportUpcallFallback(String reason) {
            reported.add(reason);
        }
    }

    private static int[] candidates() {
        return new int[] {0x401, 0x411, 0x421};
    }

    private static int select(GuestVictimSelector selector) {
        int[] page = candidates();
        return selector.select(page.length, page, new int[3], new int[3],
                new int[3]);
    }

    @Test
    void aCandidateIndexIsUsedDirectly() {
        FakeGateway gateway = new FakeGateway();
        gateway.result = 2;
        GuestVictimSelector selector = new GuestVictimSelector(gateway, FUNC);

        assertEquals(2, select(selector));
        assertEquals(1, gateway.calls);
        assertArrayEquals(candidates(), gateway.lastPage,
                "the guest sees the candidate pages");
    }

    @Test
    void anIndexOutOfRangeFails() {
        FakeGateway gateway = new FakeGateway();
        gateway.result = 5;
        GuestVictimSelector selector = new GuestVictimSelector(gateway, FUNC);

        VictimSelectorException e = assertThrows(
                VictimSelectorException.class, () -> select(selector));
        assertTrue(e.getMessage().contains("invalid page_victim result: 5"),
                e.getMessage());
    }

    @Test
    void anUpcallExceptionFails() {
        FakeGateway gateway = new FakeGateway();
        gateway.failure = new UpcallFailedException(
                UpcallFailedException.Reason.BUDGET_EXCEEDED);
        GuestVictimSelector selector = new GuestVictimSelector(gateway, FUNC);

        VictimSelectorException e = assertThrows(
                VictimSelectorException.class, () -> select(selector));
        assertTrue(e.getMessage().contains("BUDGET_EXCEEDED"),
                e.getMessage());
    }

    @Test
    void withoutAFunctionAddressTheSelectionFails() {
        FakeGateway gateway = new FakeGateway();
        GuestVictimSelector selector = new GuestVictimSelector(gateway, -1);

        VictimSelectorException e = assertThrows(
                VictimSelectorException.class, () -> select(selector));
        assertTrue(e.getMessage().contains("no page_victim function"),
                e.getMessage());
        assertEquals(0, gateway.calls);
    }

    @Test
    void settingTheFunctionAddressEnablesTheGuest() {
        FakeGateway gateway = new FakeGateway();
        gateway.result = 1;
        GuestVictimSelector selector = new GuestVictimSelector(gateway, -1);

        assertThrows(VictimSelectorException.class, () -> select(selector));
        selector.setFunctionAddress(FUNC);
        assertEquals(1, select(selector));
    }

    @Test
    void nullGatewayIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new GuestVictimSelector(null, FUNC));
    }
}