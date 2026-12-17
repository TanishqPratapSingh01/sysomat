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

/**
 * Round robin over the process identifiers (AGENTS.md task T5.3): the
 * pick walks the ready PIDs in ascending order and returns the first
 * one after the PID picked last, wrapping around at the end. The
 * running process is never picked again while another process is
 * ready, so a timer interrupt with the quantum as its period turns the
 * machine into a classic round robin: every ready process runs one
 * quantum per turn.
 *
 * <p>The scheduler is stateful only in the last-picked PID; it
 * inspects the ready list the kernel hands it and never touches
 * process states. {@link #reset()} restarts the rotation.</p>
 */
public class RoundRobinScheduler implements Scheduler {

    /** The PID picked last, {@code -1} before the first pick. */
    private int lastPicked = -1;

    @Override
    public int pick(int currentPid, int[] readyPids) {
        if (readyPids == null || readyPids.length == 0) {
            return -1;
        }
        int best = -1;
        // First ready PID after the last pick, wrapping at the end.
        for (int pid : readyPids) {
            if (pid == currentPid) {
                continue;
            }
            if (pid > lastPicked && (best == -1 || pid < best)) {
                best = pid;
            }
        }
        if (best == -1) {
            for (int pid : readyPids) {
                if (pid != currentPid && (best == -1 || pid < best)) {
                    best = pid;
                }
            }
        }
        if (best == -1) {
            // Only the running process is ready: it keeps the CPU.
            return currentPid;
        }
        lastPicked = best;
        return best;
    }

    @Override
    public void reset() {
        lastPicked = -1;
    }

    /**
     * @return the PID picked last, {@code -1} before the first pick
     *         (snapshot save, task T5.4)
     */
    public int getLastPicked() {
        return lastPicked;
    }

    /**
     * Sets the rotation cursor (snapshot restore, task T5.4).
     *
     * @param pid the PID to resume the rotation after
     */
    public void setLastPicked(int pid) {
        lastPicked = pid;
    }
}