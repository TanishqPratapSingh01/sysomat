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

import java.util.ArrayList;
import java.util.List;

/**
 * The process table of task T5.1: the kernel's registry of all
 * processes. Identifiers start at 1 (0 means "no process") and are
 * handed out consecutively; the table enforces the maximum process
 * count that the boot-info page reports. At most one process is
 * {@link #getRunning() running} on the CPU at a time.
 */
public class ProcessTable {

    private final List<Process> processes = new ArrayList<>();
    private final int maxProcesses;
    private int nextPid = 1;
    private Process running;

    /**
     * Creates an empty table that accepts at most {@code maxProcesses}
     * processes.
     *
     * @param maxProcesses the largest number of processes, positive
     * @throws IllegalArgumentException if {@code maxProcesses} is not
     *         positive
     */
    public ProcessTable(int maxProcesses) {
        if (maxProcesses <= 0) {
            throw new IllegalArgumentException(
                    "maxProcesses must be positive: " + maxProcesses);
        }
        this.maxProcesses = maxProcesses;
    }

    /**
     * Adds a process in state {@link ProcessState#READY} with the next
     * free identifier.
     *
     * @param context the initial context, not {@code null}
     * @return the new process
     * @throws IllegalStateException when the table is full
     */
    public Process add(ProcessContext context) {
        if (processes.size() >= maxProcesses) {
            throw new IllegalStateException(
                    "process table is full (" + maxProcesses + " processes)");
        }
        Process process = new Process(nextPid++, context);
        processes.add(process);
        return process;
    }

    /**
     * Looks up a process by its identifier.
     *
     * @param pid the process identifier
     * @return the process with that identifier
     * @throws IllegalArgumentException when no such process exists
     */
    public Process getByPid(int pid) {
        for (Process process : processes) {
            if (process.getPid() == pid) {
                return process;
            }
        }
        throw new IllegalArgumentException("no process with pid " + pid);
    }

    /**
     * Returns the process currently on the CPU.
     *
     * @return the process currently on the CPU, or {@code null}
     */
    public Process getRunning() {
        return running;
    }

    /**
     * Marks a process as running on the CPU; at most one process is
     * running at a time.
     *
     * @param running the new running process, or {@code null} for none
     */
    public void setRunning(Process running) {
        this.running = running;
    }

    /**
     * Returns how many processes the table holds.
     *
     * @return the number of processes in the table
     */
    public int size() {
        return processes.size();
    }

    /**
     * Returns the configured process limit.
     *
     * @return the largest number of processes
     */
    public int getMaxProcesses() {
        return maxProcesses;
    }

    /**
     * Lists all processes known to the table.
     *
     * @return an unmodifiable-style view of all processes, oldest first
     */
    public List<Process> getAll() {
        return List.copyOf(processes);
    }

    /** Drops every process; identifiers start over at 1. */
    public void reset() {
        processes.clear();
        nextPid = 1;
        running = null;
    }
}