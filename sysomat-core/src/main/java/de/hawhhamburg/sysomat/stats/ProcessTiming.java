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

/**
 * The timing record of one process in logical time (AGENTS.md section
 * 4.7: logical time counts executed instructions and idle cycles,
 * never wall-clock time). The kernel feeds it at every state
 * transition; the values answer the teaching questions of task T5.3:
 * how long did a process wait (READY) and how long did it stay in the
 * system (sojourn, from submission to termination)?
 *
 * <p>Every logical-time tick belongs to exactly one state, so the
 * identity {@code turnaround == runTicks + waitTicks + blockedTicks}
 * holds for a process that never blocks, and blocked time is excluded
 * from both waiting and running.</p>
 */
public class ProcessTiming {

    private final int pid;
    private int submittedAt = -1;
    private int firstDispatchAt = -1;
    private int finishedAt = -1;
    private long runTicks;
    private long waitTicks;
    private long blockedTicks;
    private int dispatchCount;
    /** Logical time the process last became RUNNING or READY. */
    private int sinceMark = -1;

    ProcessTiming(int pid) {
        this.pid = pid;
    }

    // --- kernel hooks (package-private, driven by the kernel) ---------

    void submitted(int logicalTime) {
        submittedAt = logicalTime;
        sinceMark = logicalTime;
    }

    void dispatched(int logicalTime, boolean wasReady) {
        if (wasReady) {
            waitTicks += logicalTime - sinceMark;
        }
        if (firstDispatchAt == -1) {
            firstDispatchAt = logicalTime;
        }
        dispatchCount++;
        sinceMark = logicalTime;
    }

    void leftRunning(int logicalTime) {
        runTicks += logicalTime - sinceMark;
        sinceMark = logicalTime;
    }

    void becameReady(int logicalTime) {
        // The blocked period ends here: it counts as blocked, neither
        // as waiting nor as running; the mark restarts at wake-up.
        blockedTicks += logicalTime - sinceMark;
        sinceMark = logicalTime;
    }

    void finished(int logicalTime) {
        if (finishedAt == -1) {
            finishedAt = logicalTime;
        }
    }

    /**
     * Restores the whole record from snapshot data (task T5.4).
     */
    void restoreAll(int restoredSubmittedAt, int restoredFirstDispatchAt,
            int restoredFinishedAt, long restoredRunTicks,
            long restoredWaitTicks, long restoredBlockedTicks,
            int restoredDispatchCount, int restoredSinceMark) {
        submittedAt = restoredSubmittedAt;
        firstDispatchAt = restoredFirstDispatchAt;
        finishedAt = restoredFinishedAt;
        runTicks = restoredRunTicks;
        waitTicks = restoredWaitTicks;
        blockedTicks = restoredBlockedTicks;
        dispatchCount = restoredDispatchCount;
        sinceMark = restoredSinceMark;
    }

    // --- read side -----------------------------------------------------

    /** @return the process identifier */
    public int getPid() {
        return pid;
    }

    /** @return the logical time of submission, {@code -1} if unknown */
    public int getSubmittedAt() {
        return submittedAt;
    }

    /** @return the logical time of the first dispatch, {@code -1} if never run */
    public int getFirstDispatchAt() {
        return firstDispatchAt;
    }

    /** @return the logical time of termination, {@code -1} while alive */
    public int getFinishedAt() {
        return finishedAt;
    }

    /** @return how many times the process was dispatched */
    public int getDispatchCount() {
        return dispatchCount;
    }

    /**
     * @return the internal since-mark (snapshot save, task T5.4): the
     *         logical time the process last changed state
     */
    public int getSinceMark() {
        return sinceMark;
    }

    /** @return the logical time the process ran on the CPU */
    public long getRunTicks() {
        return runTicks;
    }

    /** @return the logical time the process waited in the ready state */
    public long getWaitTicks() {
        return waitTicks;
    }

    /** @return the logical time the process was blocked (sleep) */
    public long getBlockedTicks() {
        return blockedTicks;
    }

    /**
     * @return the sojourn time (turnaround): from submission to
     *         termination, {@code -1} while the process is alive
     */
    public long getTurnaroundTime() {
        if (finishedAt == -1 || submittedAt == -1) {
            return -1;
        }
        return finishedAt - submittedAt;
    }
}