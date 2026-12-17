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
package de.hawhhamburg.sysomat.machine;

import de.hawhhamburg.sysomat.machine.cpu.Cpu;
import de.hawhhamburg.sysomat.machine.cpu.CpuEvent;
import de.hawhhamburg.sysomat.machine.cpu.CpuListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The run protocol of AGENTS.md section 4.7 (task T5.4): an ordered
 * record of every machine event with the logical time at which it
 * happened. External interventions — a breakpoint hit, a changed timer
 * reload, a loaded session — join the same record through
 * {@link #recordExternal(String)} with the current logical time, so
 * the protocol fully describes what the machine did and when.
 *
 * <p>Two runs from the same start state, with the same configuration
 * and the same protocol, produce the same event sequence; the log is
 * the artifact that makes this checkable. The log is headless and
 * append-only; it keeps no machine state of its own.</p>
 */
public class EventLog implements CpuListener {

    private Cpu cpu;
    private final List<Entry> entries = new ArrayList<>();

    /**
     * One protocol entry: an event text and the logical time at which
     * the machine produced it.
     */
    public static final class Entry {

        private final long logicalTime;
        private final String text;

        Entry(long logicalTime, String text) {
            this.logicalTime = logicalTime;
            this.text = text;
        }

        /** @return the logical time of the entry */
        public long getLogicalTime() {
            return logicalTime;
        }

        /** @return the event text */
        public String getText() {
            return text;
        }

        @Override
        public String toString() {
            return String.format("%08d %s", logicalTime, text);
        }
    }

    /**
     * Creates a detached log. {@link #attach(Cpu)} must be called
     * before the machine runs; the two-step form keeps the
     * construction free of {@code this}-escapes.
     */
    public EventLog() {
    }

    /**
     * Attaches the log to a CPU and starts recording its events.
     *
     * @param cpu the machine whose events are recorded, not
     *        {@code null}
     */
    public void attach(Cpu cpu) {
        if (cpu == null) {
            throw new IllegalArgumentException("cpu must not be null");
        }
        if (this.cpu != null) {
            throw new IllegalStateException("log already attached");
        }
        this.cpu = cpu;
        cpu.addCpuListener(this);
    }

    @Override
    public void onCpuEvent(CpuEvent event) {
        entries.add(new Entry(cpu.getLogicalTime(), event.describe()));
    }

    /**
     * Records an external intervention with the current logical time.
     *
     * @param description what happened outside the instruction stream
     */
    public void recordExternal(String description) {
        entries.add(new Entry(cpu.getLogicalTime(),
                "external: " + description));
    }

    /** @return an unmodifiable view of the entries, oldest first */
    public List<Entry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    /** @return the number of entries */
    public int size() {
        return entries.size();
    }

    /** Drops all entries (a new run starts a new protocol). */
    public void clear() {
        entries.clear();
    }

    /**
     * @return the event texts in order, without the time stamps — the
     *         sequence that a save/load continuation must reproduce
     */
    public List<String> getTexts() {
        List<String> texts = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            texts.add(entry.text);
        }
        return texts;
    }
}