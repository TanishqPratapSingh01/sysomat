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

/**
 * The kernel-side half of a guest upcall (AGENTS.md section 3.3, task
 * T6.6): the machine executes a guest kernel function in ring 0 with
 * interrupts disabled on the kernel stack, with a bounded instruction
 * budget. The gateway runs the function and returns its {@code eax};
 * it does not judge the result — validation and the Java fallback
 * belong to the caller ({@link GuestScheduler}, {@link
 * GuestVictimSelector}), which reports a fallback through {@link
 * #reportUpcallFallback(String)}.
 *
 * <p>The {@link Kernel} implements this interface; a test may supply a
 * fake to exercise the fallback paths without a machine.</p>
 */
public interface UpcallGateway {

    /**
     * Runs the guest {@code sched_pick} function: {@code int
     * sched_pick(int current, int* ready, int n)}. The ready-PID array
     * is placed on the upcall stack; the guest reads it through the
     * pointer.
     *
     * @param functionAddress the guest function's virtual address
     * @param currentPid      the PID holding the CPU, or {@code -1}
     * @param readyPids       the ready PIDs, ascending
     * @return the guest's {@code eax}
     * @throws UpcallFailedException when the upcall produced no result
     */
    int schedPick(int functionAddress, int currentPid, int[] readyPids)
            throws UpcallFailedException;

    /**
     * Runs the guest {@code page_victim} function: {@code int
     * page_victim(int n, int* page, int* loaded_at, int* last_access,
     * int* accessed)}. The four arrays are placed on the upcall stack,
     * one entry per eviction candidate, in load order.
     *
     * @param functionAddress the guest function's virtual address
     * @param page            the candidate virtual page numbers
     * @param loadedAt        when each candidate was loaded (logical
     *                        time)
     * @param lastAccess      when each candidate was last observed
     *                        accessed (logical time)
     * @param accessed        the A bit of each candidate's leaf entry,
     *                        0 or 1
     * @return the guest's {@code eax}, a candidate index
     * @throws UpcallFailedException when the upcall produced no result
     */
    int pageVictim(int functionAddress, int[] page, int[] loadedAt,
            int[] lastAccess, int[] accessed) throws UpcallFailedException;

    /**
     * Reports a fallback to the Java strategy as a kernel event, so the
     * reason is visible in the run protocol (AGENTS.md sections 3.3
     * and 6, task T6.6).
     *
     * @param reason what happened, one line
     */
    void reportUpcallFallback(String reason);
}