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
package de.hawhhamburg.sysomat.lang;

import de.hawhhamburg.sysomat.kernel.Process;
import de.hawhhamburg.sysomat.kernel.ProcessContext;
import de.hawhhamburg.sysomat.kernel.ProcessState;
import de.hawhhamburg.sysomat.machine.cpu.CpuState;
import de.hawhhamburg.sysomat.machine.mmu.Tlb;
import de.hawhhamburg.sysomat.scheduler.RoundRobinScheduler;
import de.hawhhamburg.sysomat.stats.ProcessTiming;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The full machine snapshot of task T5.4: everything that decides
 * what the machine does next — CPU registers and state, RAM, the TLB,
 * the devices (timer, console, swap), the kernel (process table,
 * timing records, scheduler rotation) and the loader configuration —
 * in one portable byte sequence.
 *
 * <p>Restoring a snapshot rebuilds an equivalent machine:
 * {@code save(loader)} followed by {@code restore(bytes)} yields a
 * loader whose next step produces the same event as the original
 * (AGENTS.md section 4.7 determinism). The format is versioned; a
 * wrong magic or version is refused with an
 * {@link IllegalArgumentException}.</p>
 *
 * <p>The class is headless and uses no forbidden API (AGENTS.md
 * section 3.2): it serializes to and from a byte array; file access
 * belongs to the UI module.</p>
 */
public final class MachineSnapshot {

    /** Magic of the snapshot form, ASCII "SYSS". */
    public static final int MAGIC = 0x53595353;
    /** Version of the snapshot form. */
    public static final int VERSION = 1;

    private MachineSnapshot() {
    }

    /**
     * Saves the whole machine behind the loader.
     *
     * @param loader the machine to save, not {@code null}
     * @return the portable byte sequence
     */
    public static byte[] save(Loader loader) {
        if (loader == null) {
            throw new IllegalArgumentException("loader must not be null");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        try {
            // configuration
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(loader.getRamSize());
            out.writeInt(loader.getKernel().getBootInfo().getSwapSlots());
            out.writeInt(loader.getKernel().getBootInfo().getMaxProcesses());
            // RAM
            byte[] ram = loader.getMemory().dump();
            out.writeInt(ram.length);
            out.write(ram);
            // register file
            byte[] registers = loader.getRegisters().toBytes();
            out.writeInt(registers.length);
            out.write(registers);
            // CPU state
            out.writeInt(loader.getCpu().getState().ordinal());
            out.writeLong(loader.getCpu().getLogicalTime());
            int[] pending = loader.getCpu().getPendingInterrupts();
            out.writeInt(pending.length);
            for (int vector : pending) {
                out.writeInt(vector);
            }
            out.writeBoolean(loader.getCpu().isPendingCrashAfterIret());
            List<Integer> breakpoints = loader.getCpu().getBreakpoints();
            out.writeInt(breakpoints.size());
            for (int address : breakpoints) {
                out.writeInt(address);
            }
            // timer
            out.writeInt(loader.getTimer().getReload());
            out.writeBoolean(loader.getTimer().isEnabled());
            out.writeInt(loader.getTimer().getCounter());
            // console
            List<Integer> output = loader.getConsole().getOutput();
            out.writeInt(output.size());
            for (int value : output) {
                out.writeInt(value);
            }
            // swap
            byte[] storage = loader.getSwap().dumpStorage();
            out.writeInt(loader.getSwap().getSlot());
            out.writeInt(loader.getSwap().getFrame());
            out.writeInt(loader.getSwap().getStatus());
            out.writeInt(storage.length);
            out.write(storage);
            // TLB
            Tlb tlb = loader.getMmu().getTlb();
            out.writeInt(tlb.getCapacity());
            out.writeInt(tlb.getNextInsert());
            out.writeInt(tlb.getCurrentCr3());
            out.writeBoolean(tlb.isCr3Loaded());
            out.writeLong(tlb.getHitCount());
            out.writeLong(tlb.getMissCount());
            out.writeLong(tlb.getFlushCount());
            out.writeLong(tlb.getEvictionCount());
            for (int i = 0; i < tlb.getCapacity(); i++) {
                Tlb.Entry entry = tlb.getEntry(i);
                out.writeBoolean(entry.isValid());
                if (entry.isValid()) {
                    out.writeInt(entry.getVirtualPage());
                    out.writeInt(entry.getFrame());
                    out.writeInt(entry.getLeafEntry());
                    out.writeInt(entry.getLeafAddress());
                }
            }
            // kernel: process table
            out.writeInt(loader.getKernel().getRunning() == null
                    ? -1 : loader.getKernel().getRunning().getPid());
            List<Process> processes = loader.getKernel().getTable().getAll();
            out.writeInt(processes.size());
            for (Process process : processes) {
                ProcessContext context = process.getContext();
                out.writeInt(process.getPid());
                out.writeInt(process.getState().ordinal());
                out.writeInt(process.getExitCode());
                out.writeInt(process.getFaultVector());
                out.writeInt(process.getSleepTicks());
                out.writeInt(context.getEax());
                out.writeInt(context.getEbx());
                out.writeInt(context.getEcx());
                out.writeInt(context.getEdx());
                out.writeInt(context.getEbp());
                out.writeInt(context.getEsp());
                out.writeInt(context.getEip());
                out.writeInt(context.getEflags());
                out.writeInt(context.getCr3());
                out.writeInt(context.getKsp());
            }
            // kernel: timing records
            List<ProcessTiming> timings =
                    loader.getKernel().getTimingTracker().getAll();
            out.writeInt(timings.size());
            for (ProcessTiming timing : timings) {
                out.writeInt(timing.getPid());
                out.writeInt(timing.getSubmittedAt());
                out.writeInt(timing.getFirstDispatchAt());
                out.writeInt(timing.getFinishedAt());
                out.writeLong(timing.getRunTicks());
                out.writeLong(timing.getWaitTicks());
                out.writeLong(timing.getBlockedTicks());
                out.writeInt(timing.getDispatchCount());
                out.writeInt(timing.getSinceMark());
            }
            // scheduler rotation (round robin only)
            out.writeInt(loader.getKernel().getScheduler()
                    instanceof RoundRobinScheduler
                    ? ((RoundRobinScheduler) loader.getKernel().getScheduler())
                            .getLastPicked()
                    : -1);
            // loader reconstruction state
            out.writeInt(loader.getIdtFrame());
            out.writeInt(loader.getParkFrame());
            out.writeInt(loader.getAllocatorNext());
            Map<Integer, Integer> shared = loader.getSharedTablesCopy();
            out.writeInt(shared.size());
            for (Map.Entry<Integer, Integer> entry : shared.entrySet()) {
                out.writeInt(entry.getKey());
                out.writeInt(entry.getValue());
            }
        } catch (IOException e) {
            // A ByteArrayOutputStream never fails; this cannot happen.
            throw new IllegalStateException("snapshot serialization failed", e);
        }
        return bytes.toByteArray();
    }

    /**
     * Restores a machine from {@link #save(Loader)} data.
     *
     * @param data the byte sequence
     * @return an equivalent loader, ready to run
     * @throws IllegalArgumentException if the data is malformed or of
     *         an unknown version
     */
    public static Loader restore(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("snapshot data must not be null");
        }
        DataInputStream in = new DataInputStream(
                new java.io.ByteArrayInputStream(data));
        try {
            int magic = in.readInt();
            int version = in.readInt();
            if (magic != MAGIC || version != VERSION) {
                throw new IllegalArgumentException(
                        "unknown snapshot format: magic=0x"
                                + Integer.toHexString(magic)
                                + " version=" + version);
            }
            int ramSize = in.readInt();
            int swapSlots = in.readInt();
            int maxProcesses = in.readInt();
            Loader loader = new Loader(ramSize, swapSlots, maxProcesses);

            int ramLength = in.readInt();
            byte[] ram = new byte[ramLength];
            in.readFully(ram);
            loader.getMemory().load(ram);

            int registerLength = in.readInt();
            byte[] registers = new byte[registerLength];
            in.readFully(registers);
            loader.getRegisters().restoreFrom(registers);

            loader.getCpu().restoreState(
                    CpuState.values()[in.readInt()]);
            loader.getCpu().setLogicalTime(in.readLong());
            int pendingCount = in.readInt();
            int[] pending = new int[pendingCount];
            for (int i = 0; i < pendingCount; i++) {
                pending[i] = in.readInt();
            }
            loader.getCpu().restorePendingInterrupts(pending);
            loader.getCpu().setPendingCrashAfterIret(in.readBoolean());
            int breakpointCount = in.readInt();
            List<Integer> breakpoints = new ArrayList<>();
            for (int i = 0; i < breakpointCount; i++) {
                breakpoints.add(in.readInt());
            }
            loader.getCpu().restoreBreakpoints(breakpoints);

            loader.getTimer().setReload(in.readInt());
            loader.getTimer().setEnabled(in.readBoolean());
            loader.getTimer().setCounter(in.readInt());

            int outputCount = in.readInt();
            List<Integer> output = new ArrayList<>();
            for (int i = 0; i < outputCount; i++) {
                output.add(in.readInt());
            }
            loader.getConsole().restoreOutput(output);

            int swapSlot = in.readInt();
            int swapFrame = in.readInt();
            int swapStatus = in.readInt();
            byte[] storage = new byte[in.readInt()];
            in.readFully(storage);
            loader.getSwap().restoreRegisters(swapSlot, swapFrame,
                    swapStatus, storage);

            Tlb tlb = loader.getMmu().getTlb();
            int capacity = in.readInt();
            if (capacity != tlb.getCapacity()) {
                throw new IllegalArgumentException(
                        "TLB capacity mismatch: snapshot " + capacity
                                + ", machine " + tlb.getCapacity());
            }
            int nextInsert = in.readInt();
            int currentCr3 = in.readInt();
            boolean cr3Loaded = in.readBoolean();
            long hits = in.readLong();
            long misses = in.readLong();
            long flushes = in.readLong();
            long evictions = in.readLong();
            for (int i = 0; i < capacity; i++) {
                if (in.readBoolean()) {
                    tlb.restoreEntry(i, in.readInt(), in.readInt(),
                            in.readInt(), in.readInt(), true);
                }
            }
            tlb.restoreCounters(nextInsert, currentCr3, cr3Loaded,
                    hits, misses, flushes, evictions);

            // process table: reset, then rebuild in PID order
            loader.getKernel().reset();
            int runningPid = in.readInt();
            int processCount = in.readInt();
            Process running = null;
            for (int i = 0; i < processCount; i++) {
                int pid = in.readInt();
                ProcessState state = ProcessState.values()[in.readInt()];
                int exitCode = in.readInt();
                int faultVector = in.readInt();
                int sleepTicks = in.readInt();
                ProcessContext context = new ProcessContext();
                context.setEax(in.readInt());
                context.setEbx(in.readInt());
                context.setEcx(in.readInt());
                context.setEdx(in.readInt());
                context.setEbp(in.readInt());
                context.setEsp(in.readInt());
                context.setEip(in.readInt());
                context.setEflags(in.readInt());
                context.setCr3(in.readInt());
                context.setKsp(in.readInt());
                Process process = loader.getKernel().getTable().add(context);
                if (process.getPid() != pid) {
                    throw new IllegalArgumentException(
                            "snapshot process order broken: expected pid "
                                    + pid + ", got " + process.getPid());
                }
                process.setState(state);
                process.setExitCode(exitCode);
                process.setFaultVector(faultVector);
                process.setSleepTicks(sleepTicks);
                loader.getKernel().getBootInfo().setCr3(pid, context.getCr3());
                if (pid == runningPid) {
                    running = process;
                }
            }
            loader.getKernel().getTable().setRunning(running);

            int timingCount = in.readInt();
            for (int i = 0; i < timingCount; i++) {
                int pid = in.readInt();
                loader.getKernel().getTimingTracker().restoreTiming(pid,
                        in.readInt(), in.readInt(), in.readInt(),
                        in.readLong(), in.readLong(), in.readLong(),
                        in.readInt(), in.readInt());
            }

            int lastPicked = in.readInt();
            if (loader.getKernel().getScheduler()
                    instanceof RoundRobinScheduler && lastPicked != -1) {
                ((RoundRobinScheduler) loader.getKernel().getScheduler())
                        .setLastPicked(lastPicked);
            }

            loader.restoreSharedPages(in.readInt(), in.readInt());
            loader.restoreAllocatorNext(in.readInt());
            int sharedCount = in.readInt();
            Map<Integer, Integer> shared = new HashMap<>();
            for (int i = 0; i < sharedCount; i++) {
                shared.put(in.readInt(), in.readInt());
            }
            loader.restoreSharedTables(shared);

            // the fresh CPU has no handlers yet
            loader.registerKernelHandlers();
            return loader;
        } catch (IOException e) {
            throw new IllegalArgumentException("snapshot truncated", e);
        }
    }
}