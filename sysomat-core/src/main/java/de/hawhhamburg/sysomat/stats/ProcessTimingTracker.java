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
package de.hawhhamburg.sysomat.stats;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Collects the {@link ProcessTiming} records of all processes (task
 * T5.3). The kernel feeds one tracker; the records answer the
 * scheduling questions in logical time (AGENTS.md section 4.7):
 * waiting time, sojourn time, dispatch counts. The tracker keeps no
 * machine state and is safe to query while the machine runs.
 */
public class ProcessTimingTracker {

    private final Map<Integer, ProcessTiming> timings = new HashMap<>();

    /**
     * @param pid the process identifier
     * @return the timing record, created on first use
     */
    public ProcessTiming timingFor(int pid) {
        ProcessTiming timing = timings.get(pid);
        if (timing == null) {
            timing = new ProcessTiming(pid);
            timings.put(pid, timing);
        }
        return timing;
    }

    // --- kernel hooks ---------------------------------------------------

    /** Records the submission of a process at the given logical time. */
    public void submitted(int pid, int logicalTime) {
        timingFor(pid).submitted(logicalTime);
    }

    /**
     * Records a dispatch. {@code wasReady} marks a process that waited
     * in the ready state (its waiting time closes here); the first
     * dispatch of a process closes the submission-to-first-run period.
     */
    public void dispatched(int pid, int logicalTime, boolean wasReady) {
        timingFor(pid).dispatched(logicalTime, wasReady);
    }

    /** Records that a running process left the CPU. */
    public void leftRunning(int pid, int logicalTime) {
        timingFor(pid).leftRunning(logicalTime);
    }

    /** Records that a blocked process became ready again. */
    public void becameReady(int pid, int logicalTime) {
        timingFor(pid).becameReady(logicalTime);
    }

    /** Records the termination of a process. */
    public void finished(int pid, int logicalTime) {
        timingFor(pid).finished(logicalTime);
    }

    /**
     * Restores one record from snapshot data (task T5.4).
     */
    public void restoreTiming(int pid, int submittedAt, int firstDispatchAt,
            int finishedAt, long runTicks, long waitTicks, long blockedTicks,
            int dispatchCount, int sinceMark) {
        timingFor(pid).restoreAll(submittedAt, firstDispatchAt, finishedAt,
                runTicks, waitTicks, blockedTicks, dispatchCount, sinceMark);
    }

    /** @return the record of a process, or {@code null} when unknown */
    public ProcessTiming get(int pid) {
        return timings.get(pid);
    }

    /** @return the records of all known processes, by PID ascending */
    public List<ProcessTiming> getAll() {
        List<ProcessTiming> all = new ArrayList<>(timings.values());
        all.sort((a, b) -> Integer.compare(a.getPid(), b.getPid()));
        return all;
    }

    /** Drops all records (machine rebuild). */
    public void reset() {
        timings.clear();
    }
}