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
 * One entry of the process table (task T5.1): a process identifier, a
 * lifecycle state and the saved {@link ProcessContext}. The machine
 * itself holds no per-process hardware state — the address space lives
 * behind {@code cr3}, the kernel stack behind {@code ksp}, and both are
 * part of the context.
 */
public class Process {

    private final int pid;
    private final ProcessContext context;
    private ProcessState state;
    private int exitCode;
    private int faultVector;
    private int sleepTicks;

    /**
     * Creates a process in state {@link ProcessState#READY}.
     *
     * @param pid     the process identifier, positive
     * @param context the initial context, not {@code null}
     */
    public Process(int pid, ProcessContext context) {
        if (pid <= 0) {
            throw new IllegalArgumentException("pid must be positive: " + pid);
        }
        if (context == null) {
            throw new IllegalArgumentException("context must not be null");
        }
        this.pid = pid;
        this.context = context;
        this.state = ProcessState.READY;
    }

    /** @return the process identifier */
    public int getPid() {
        return pid;
    }

    /** @return the current lifecycle state */
    public ProcessState getState() {
        return state;
    }

    /**
     * @param state the new lifecycle state
     */
    public void setState(ProcessState state) {
        this.state = state;
    }

    /** @return the saved execution context */
    public ProcessContext getContext() {
        return context;
    }

    /**
     * @return the exit code of a terminated process: the {@code code}
     *         argument of its {@code exit} syscall
     */
    public int getExitCode() {
        return exitCode;
    }

    /** @param exitCode the new exit code */
    public void setExitCode(int exitCode) {
        this.exitCode = exitCode;
    }

    /**
     * @return the vector that ended the process with an exception
     *         (#DE 0, #UD 6, #GP 13, #PF 14, or the syscall vector for
     *         an unknown syscall), 0 when the process exited cleanly
     */
    public int getFaultVector() {
        return faultVector;
    }

    /** @param faultVector the new fault vector */
    public void setFaultVector(int faultVector) {
        this.faultVector = faultVector;
    }

    /**
     * @return the remaining timer interrupts of a blocked process
     *         (task T5.2: {@code sleep} counts them down)
     */
    public int getSleepTicks() {
        return sleepTicks;
    }

    /** @param sleepTicks the new remaining timer interrupts */
    public void setSleepTicks(int sleepTicks) {
        this.sleepTicks = sleepTicks;
    }

    @Override
    public String toString() {
        return "Process[pid=" + pid + ", state=" + state + "]";
    }
}