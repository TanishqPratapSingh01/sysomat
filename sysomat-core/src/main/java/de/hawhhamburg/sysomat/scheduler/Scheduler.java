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
 * The scheduling decision of the operating system (AGENTS.md sections
 * 3.3 and 4.6): given the process that currently holds the CPU and the
 * processes that are ready to run, the scheduler picks the next one.
 * The kernel calls it after a voluntary leave ({@code yield},
 * {@code sleep}, termination, fault) and after a timer interrupt; the
 * decision itself is pure state inspection — the scheduler does not
 * move processes between states.
 *
 * <p>The shape mirrors the SysC upcall of AGENTS.md section 3.3
 * ({@code int sched_pick(int current, int* ready, int n)}), so a guest
 * scheduler can replace the Java one without a new contract.</p>
 */
public interface Scheduler {

    /**
     * Picks the next process to run.
     *
     * @param currentPid the PID of the process that holds the CPU, or
     *            {@code -1} when no process runs
     * @param readyPids  the PIDs of all ready processes, ascending;
     *            {@code currentPid} is not part of it while that
     *            process runs
     * @return the PID to run next, or {@code -1} when no process is
     *         ready
     */
    int pick(int currentPid, int[] readyPids);

    /**
     * Forgets any scheduling history (task reset, machine rebuild).
     * The default keeps the policy stateless.
     */
    default void reset() {
        // stateless by default
    }
}