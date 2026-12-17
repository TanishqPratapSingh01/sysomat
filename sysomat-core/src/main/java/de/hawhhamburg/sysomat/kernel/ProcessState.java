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
 * The lifecycle states of a process (task T5.1, AGENTS.md section 5 of
 * the task list): a process starts {@link #READY}, runs as
 * {@link #RUNNING}, waits for an event (for example {@code sleep}) as
 * {@link #BLOCKED} and ends as {@link #TERMINATED}.
 */
public enum ProcessState {
    /** Waiting for the CPU; the scheduler picks it next. */
    READY,
    /** Currently executing on the simulated CPU. */
    RUNNING,
    /** Waiting for an event such as the timer or a syscall argument. */
    BLOCKED,
    /** Finished; its address space may be reused. */
    TERMINATED
}