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
package de.hawhhamburg.sysomat.ui;

import de.hawhhamburg.sysomat.machine.EventLog;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The bounded, filterable event list of task T7.3. The machine executor
 * appends drained protocol entries while the Swing event dispatch thread
 * reads an immutable snapshot of the filtered rows. A ring buffer keeps
 * at most {@link #DEFAULT_CAPACITY} entries; older entries are evicted.
 * Selection is expressed as a stable sequence number so the micro-step
 * control can walk through the events of one atomically executed
 * instruction without executing it again.
 *
 * <p>The class is headless and safe for one writer and concurrent
 * readers. All mutable ring state is guarded by this object's monitor;
 * row readers use the volatile immutable {@link #visible} snapshot.</p>
 */
public final class EventListModel {

    /** Default maximum number of retained events (task T7.3). */
    public static final int DEFAULT_CAPACITY = 100_000;

    /** One immutable event and its stable position in the event stream. */
    public static final class Record {
        private final long sequence;
        private final long logicalTime;
        private final EventLog.Entry.Kind kind;
        private final String text;
        private final String normalizedText;

        private Record(long sequence, long logicalTime,
                EventLog.Entry.Kind kind, String text) {
            this.sequence = sequence;
            this.logicalTime = logicalTime;
            this.kind = kind;
            this.text = text;
            this.normalizedText = text.toLowerCase(Locale.ROOT);
        }

        /** @return the stable, one-based sequence number */
        public long getSequence() {
            return sequence;
        }

        /** @return the machine's logical time */
        public long getLogicalTime() {
            return logicalTime;
        }

        /** @return the filter category */
        public EventLog.Entry.Kind getKind() {
            return kind;
        }

        /** @return the stable event description */
        public String getText() {
            return text;
        }

        /** @return the one-line representation shown in the event list */
        public String format() {
            return String.format("#%d %08d %s %s", sequence, logicalTime,
                    kind, text);
        }

        @Override
        public String toString() {
            return format();
        }
    }

    private final int capacity;
    private final ArrayDeque<Record> ring = new ArrayDeque<>();

    private long nextSequence = 1;
    private EventLog.Entry.Kind filterKind;
    private String filterText = "";

    private volatile List<Record> visible = List.of();
    private volatile long selectedSequence = -1;
    private volatile Record selectedRecord;
    private volatile int selectedRow = -1;

    /** Creates a list with the default capacity of 100,000 events. */
    public EventListModel() {
        this(DEFAULT_CAPACITY);
    }

    /**
     * @param capacity the maximum number of retained events, positive
     */
    public EventListModel(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException(
                    "capacity must be positive: " + capacity);
        }
        this.capacity = capacity;
    }

    /**
     * Appends one drained protocol entry.
     *
     * @param entry the entry, not {@code null}
     */
    public void append(EventLog.Entry entry) {
        if (entry == null) {
            throw new IllegalArgumentException("entry must not be null");
        }
        append(entry.getLogicalTime(), entry.getKind(), entry.getText());
    }

    /**
     * Appends a batch and rebuilds the visible snapshot only once.
     *
     * @param entries the drained entries, oldest first
     */
    public void append(List<EventLog.Entry> entries) {
        synchronized (this) {
            for (EventLog.Entry entry : entries) {
                addLocked(entry.getLogicalTime(), entry.getKind(),
                        entry.getText());
            }
            rebuildVisibleLocked();
        }
    }

    /**
     * Appends one event directly; useful for external UI protocol
     * messages and headless tests.
     *
     * @param logicalTime the machine's logical time
     * @param kind the filter category, not {@code null}
     * @param text the event description, not {@code null}
     */
    public synchronized void append(long logicalTime,
            EventLog.Entry.Kind kind, String text) {
        if (kind == null || text == null) {
            throw new IllegalArgumentException(
                    "kind and text must not be null");
        }
        addLocked(logicalTime, kind, text);
        rebuildVisibleLocked();
    }

    private void addLocked(long logicalTime, EventLog.Entry.Kind kind,
            String text) {
        if (kind == null || text == null) {
            throw new IllegalArgumentException(
                    "kind and text must not be null");
        }
        ring.addLast(new Record(nextSequence++, logicalTime, kind, text));
        while (ring.size() > capacity) {
            ring.removeFirst();
        }
        evictSelectionIfNecessaryLocked();
    }

    private void evictSelectionIfNecessaryLocked() {
        if (selectedRecord == null || ring.isEmpty()) {
            return;
        }
        long oldest = ring.peekFirst().sequence;
        long newest = ring.peekLast().sequence;
        if (selectedSequence < oldest || selectedSequence > newest) {
            clearSelectionLocked();
        }
    }

    /**
     * Sets the category and text filters. A {@code null} category and a
     * blank query each mean "no restriction".
     *
     * @param kind the required category, or {@code null} for all
     * @param query the case-insensitive text fragment, may be
     *        {@code null}
     */
    public synchronized void setFilter(EventLog.Entry.Kind kind,
            String query) {
        filterKind = kind;
        filterText = query == null ? ""
                : query.trim().toLowerCase(Locale.ROOT);
        rebuildVisibleLocked();
    }

    /** @return the category filter, {@code null} means all categories */
    public synchronized EventLog.Entry.Kind getFilterKind() {
        return filterKind;
    }

    /** @return the normalized text filter */
    public synchronized String getFilterText() {
        return filterText;
    }

    private void rebuildVisibleLocked() {
        List<Record> matching = new ArrayList<>();
        for (Record record : ring) {
            if ((filterKind == null || record.kind == filterKind)
                    && (filterText.isEmpty()
                            || record.normalizedText.contains(filterText))) {
                matching.add(record);
            }
        }
        visible = Collections.unmodifiableList(matching);
        updateSelectedRowLocked();
    }

    private void updateSelectedRowLocked() {
        selectedRow = -1;
        if (selectedRecord == null) {
            return;
        }
        List<Record> snapshot = visible;
        for (int i = 0; i < snapshot.size(); i++) {
            if (snapshot.get(i).sequence == selectedSequence) {
                selectedRow = i;
                return;
            }
        }
    }

    /** @return the number of currently visible, filtered rows */
    public int getRowCount() {
        return visible.size();
    }

    /**
     * @param index the visible row index
     * @return the formatted event line
     */
    public String getRow(int index) {
        return visible.get(index).format();
    }

    /**
     * @param index the visible row index
     * @return the immutable event at that row
     */
    public Record getRecord(int index) {
        return visible.get(index);
    }

    /** @return the immutable filtered snapshot, oldest first */
    public List<Record> getVisibleRecords() {
        return visible;
    }

    /** @return the number of retained events before filtering */
    public synchronized int size() {
        return ring.size();
    }

    /** @return the ring capacity */
    public int getCapacity() {
        return capacity;
    }

    /** @return the newest assigned sequence number, zero when empty */
    public synchronized long getLastSequence() {
        return nextSequence - 1;
    }

    /**
     * Returns retained events newer than a sequence number, without
     * applying the display filter. The controller uses this to collect
     * the events of one instruction for micro-stepping.
     *
     * @param sequence the exclusive lower sequence bound
     * @return the matching events, oldest first
     */
    public synchronized List<Record> recordsSince(long sequence) {
        List<Record> result = new ArrayList<>();
        for (Record record : ring) {
            if (record.sequence > sequence) {
                result.add(record);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Selects an event by its stable sequence number. A negative number
     * clears the selection. If the event has been evicted, the selection
     * is cleared as well.
     *
     * @param sequence the sequence number or a negative value
     */
    public synchronized void select(long sequence) {
        if (sequence < 0) {
            clearSelectionLocked();
            return;
        }
        for (Record record : ring) {
            if (record.sequence == sequence) {
                selectedSequence = sequence;
                selectedRecord = record;
                updateSelectedRowLocked();
                return;
            }
        }
        clearSelectionLocked();
    }

    /** Clears the current event selection. */
    public synchronized void clearSelection() {
        clearSelectionLocked();
    }

    private void clearSelectionLocked() {
        selectedSequence = -1;
        selectedRecord = null;
        selectedRow = -1;
    }

    /** @return the selected sequence number, negative when none */
    public long getSelectedSequence() {
        return selectedSequence;
    }

    /** @return the selected event, or {@code null} */
    public Record getSelectedRecord() {
        return selectedRecord;
    }

    /** @return the selected visible row, or {@code -1} */
    public int getSelectedRow() {
        return selectedRow;
    }

    /**
     * Drops all events and the selection and restarts sequence numbering.
     * The current filters are preserved.
     */
    public synchronized void clear() {
        ring.clear();
        nextSequence = 1;
        clearSelectionLocked();
        rebuildVisibleLocked();
    }
}