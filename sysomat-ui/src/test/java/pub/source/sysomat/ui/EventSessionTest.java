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
package pub.source.sysomat.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import pub.source.sysomat.machine.EventLog;

/** Headless session round trips using the same loader binding as MainWindow. */
class EventSessionTest {
    private final AppModel app = new AppModel(Locale.ENGLISH,
            Theme.WORKBENCH, TestMachines.sampleLoader());

    private MachineController bind() {
        MachineController controller = new MachineController(app.getLoader());
        app.addPropertyChangeListener(e -> {
            if (AppModel.PROP_SESSION.equals(e.getPropertyName())) {
                controller.setLoader(app.getLoader(), app.loadingHistory());
            }
        });
        return controller;
    }

    private byte[] save(MachineController controller) {
        controller.pauseAndWait();
        return controller.readValue(() -> app.saveSession(controller.snapshotHistory()));
    }

    private static List<String> trace(EventListModel model) {
        return model.recordsSince(0).stream().map(event ->
                event.getSequence() + ":" + event.getLogicalTime() + ":"
                + event.getKind() + ":" + event.getText()).toList();
    }

    @Test
    void restoresUnfilteredHistoryAndContinuesWithoutReplay() {
        try (MachineController controller = bind()) {
            EventListModel events = controller.getEventModel();
            controller.step();
            controller.awaitIdle();
            controller.microStep();
            controller.awaitIdle();
            List<String> before = trace(events);
            assertTrue(before.size() >= 2);
            long selected = events.getSelectedSequence();
            long generation = events.getGeneration();
            events.setFilter(EventLog.Entry.Kind.EXCEPTION_DELIVERY, "");
            assertEquals(0, events.getRowCount());
            byte[] data = save(controller);
            assertEquals(2, ByteBuffer.wrap(data).getInt(4));
            controller.step();
            controller.awaitIdle();
            List<String> expected = trace(events);
            List<EventListModel.Record> observed = new ArrayList<>();
            events.addListener((source, record) -> observed.add(record));
            app.loadSession(data);
            assertTrue(observed.isEmpty());
            assertTrue(events.getGeneration() > generation);
            assertEquals(before, trace(events));
            assertEquals(0, events.getRowCount());
            events.setFilter(null, "");
            assertEquals(selected, events.getSelectedSequence());
            assertEquals(0, controller.getMicroStepIndex());
            controller.microStep();
            controller.awaitIdle();
            assertEquals(selected + 1, events.getSelectedSequence());
            assertEquals(before, trace(events));
            controller.step();
            controller.awaitIdle();
            assertEquals(expected, trace(events));
            app.newSession();
            assertEquals(0, events.size());
            assertFalse(controller.canMicroStep());
        }
    }

    @Test
    void legacyLoadClearsHistoryAndSelection() {
        try (MachineController controller = bind()) {
            byte[] legacy = save(controller);
            assertEquals(1, ByteBuffer.wrap(legacy).getInt(4));
            controller.step();
            controller.awaitIdle();
            app.loadSession(legacy);
            assertEquals(0, controller.getEventModel().size());
            assertFalse(controller.canMicroStep());
            assertEquals(-1, controller.getEventModel().getSelectedSequence());
        }
    }

    @Test
    void evictedPrefixDoesNotRenumberRetainedEvents() {
        EventListModel small = new EventListModel(2);
        small.append(0, EventLog.Entry.Kind.EXTERNAL, "first");
        small.append(1, EventLog.Entry.Kind.MEMORY_READ, "read");
        small.append(2, EventLog.Entry.Kind.EXCEPTION_DELIVERY, "fault ä");
        byte[] saved = app.saveSession(small.snapshot(List.of(), -1));
        EventListModel restored = new EventListModel();
        restored.restore(SessionStore.load(saved).history());
        assertEquals(trace(small), trace(restored));
        assertEquals(1, restored.getMemoryAccessCount());
        restored.append(3, EventLog.Entry.Kind.EXTERNAL, "next");
        assertEquals(4, restored.getLastSequence());
    }

    @Test
    void invalidHistoryIsRejectedBeforeReplacingTheMachine() {
        try (MachineController controller = bind()) {
            int offset = save(controller).length;
            EventListModel events = controller.getEventModel();
            events.append(0, EventLog.Entry.Kind.EXTERNAL, "test");
            byte[] data = save(controller);
            var loader = app.getLoader();
            for (int field : new int[] {0, 12, 16, 20}) {
                byte[] bad = data.clone();
                ByteBuffer.wrap(bad).putInt(offset + field, Integer.MAX_VALUE);
                assertThrows(IllegalArgumentException.class, () -> app.loadSession(bad));
            }
            byte[] bad = data.clone();
            ByteBuffer.wrap(bad).putLong(offset + 4, Long.MAX_VALUE);
            assertThrows(IllegalArgumentException.class, () -> app.loadSession(bad));
            ByteBuffer.wrap(bad).putLong(offset + 4, 1).putInt(data.length - 8, Integer.MAX_VALUE);
            assertThrows(IllegalArgumentException.class, () -> app.loadSession(bad));
            assertThrows(IllegalArgumentException.class, () ->
                    app.loadSession(Arrays.copyOf(data, data.length - 1)));
            assertSame(loader, app.getLoader());
            assertEquals(1, events.size());
        }
    }
}
