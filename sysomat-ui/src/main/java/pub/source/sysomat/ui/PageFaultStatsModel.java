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
package pub.source.sysomat.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import pub.source.sysomat.kernel.PageFaultHandler;
import pub.source.sysomat.kernel.Process;
import pub.source.sysomat.lang.Loader;

/**
 * Headless live page-fault statistics model (task T8.3). It listens to
 * the Java {@link PageFaultHandler} of the current machine
 * ({@link PageFaultHandler.StatisticsListener}) and records every
 * reported page access (TLB hit or miss) and every page fault (vector
 * 14 delivered to the Java handler) with its logical time. {@link
 * #refresh()} — called by the view under the controller's read lock —
 * samples the current logical time and publishes an immutable {@link
 * Sample} with the working-set sizes and fault rates of a configurable
 * sliding window.
 *
 * <p>Semantics for a sample at logical time {@code T} with window
 * {@code W}:</p>
 * <ul>
 *   <li>the interval is {@code [max(0, T-W), T]} inclusive;</li>
 *   <li>the duration is {@code min(W, max(1, T))};</li>
 *   <li>the working set of an address space ({@code cr3}) is the number
 *       of distinct virtual pages with an access event in the
 *       interval;</li>
 *   <li>a rate is {@code faultsInWindow * 1000.0 / duration}.</li>
 * </ul>
 *
 * <p>The handler reports an access before the fault of the same
 * faulting translation, and this model keeps the arrival order, so a
 * faulted page is already part of the working set. Global fault totals
 * and rates are computed from <em>all</em> fault events directly — an
 * event whose {@code cr3} maps to no process context still counts
 * globally; per-process rows exist only for {@code cr3} values that
 * map to a process context at sample time.</p>
 *
 * <p>Events are pruned only beyond the maximum selectable window and
 * bounded at {@link #MAX_EVENTS} raw events; samples are bounded at
 * {@link #MAX_SAMPLES}. Events dropped at the raw-event bound are
 * counted in {@link #getDroppedEvents()} (sample-bound evictions are
 * derived data and are not counted). All published samples are
 * immutable; the class is internally synchronized because listener
 * callbacks run on the machine executor while {@link #refresh()}
 * runs on the Swing thread under the controller's read lock.</p>
 */
public final class PageFaultStatsModel
        implements PageFaultHandler.StatisticsListener {

    /** The default sliding window in logical ticks. */
    public static final long DEFAULT_WINDOW_TICKS = 1000;

    /** The largest selectable sliding window in logical ticks. */
    public static final long MAX_WINDOW_TICKS = 1_000_000;

    /** The maximum number of retained raw events. */
    public static final int MAX_EVENTS = 100_000;

    /** The maximum number of retained samples. */
    public static final int MAX_SAMPLES = 10_000;

    /** The CSV header line of {@link #toCsv()}. */
    public static final String CSV_HEADER = "logical_time,pid,cr3,"
            + "working_set,faults_in_window,faults_per_1000_ticks,"
            + "window_ticks,dropped_events";

    private Loader loader;
    private boolean listening;
    private long windowTicks = DEFAULT_WINDOW_TICKS;
    private int selectedPid;
    private final ArrayDeque<Event> events = new ArrayDeque<>();
    private final ArrayDeque<Sample> samples = new ArrayDeque<>();
    private long droppedEvents;

    /**
     * Creates the model around a machine and registers as statistics
     * listener on its Java page-fault handler, if the machine has one
     * (machines without a frame pool have no handler and simply
     * produce no events).
     *
     * @param loader the machine, not {@code null}
     * @throws IllegalArgumentException if the loader is {@code null}
     */
    public PageFaultStatsModel(Loader loader) {
        if (loader == null) {
            throw new IllegalArgumentException("loader must not be null");
        }
        this.loader = loader;
        attach();
    }

    /**
     * Binds the model to a different machine: detaches the listener
     * from the old handler, attaches it to the new one and resets the
     * whole history (events, samples, dropped counter and process
     * selection). The configured window survives.
     *
     * @param newLoader the new machine, not {@code null}
     * @throws IllegalArgumentException if the loader is {@code null}
     */
    public synchronized void setLoader(Loader newLoader) {
        if (newLoader == null) {
            throw new IllegalArgumentException("loader must not be null");
        }
        detach();
        loader = newLoader;
        events.clear();
        samples.clear();
        droppedEvents = 0;
        selectedPid = 0;
        attach();
    }

    private void attach() {
        PageFaultHandler handler = loader.getPageFaultHandler();
        if (handler != null) {
            handler.addStatisticsListener(this);
            listening = true;
        }
    }

    private void detach() {
        if (listening) {
            PageFaultHandler handler = loader.getPageFaultHandler();
            if (handler != null) {
                handler.removeStatisticsListener(this);
            }
            listening = false;
        }
    }

    /**
     * Records a page access (TLB hit or miss) reported by the Java
     * handler. Runs on the machine executor; must stay cheap.
     *
     * @param cr3         the address space of the access
     * @param virtualPage the accessed virtual page number
     * @param logicalTime the logical time of the access
     */
    @Override
    public synchronized void onPageAccess(int cr3, int virtualPage,
            long logicalTime) {
        record(new Event(cr3, virtualPage, logicalTime, false));
    }

    /**
     * Records a page fault (vector 14) delivered to the Java handler.
     * Runs on the machine executor; must stay cheap.
     *
     * @param cr3         the address space of the fault
     * @param virtualPage the faulted virtual page number
     * @param logicalTime the logical time of the fault
     */
    @Override
    public synchronized void onPageFault(int cr3, int virtualPage,
            long logicalTime) {
        record(new Event(cr3, virtualPage, logicalTime, true));
    }

    private void record(Event event) {
        events.addLast(event);
        while (events.size() > MAX_EVENTS) {
            events.pollFirst();
            droppedEvents++;
        }
    }

    /**
     * Samples the current logical time of the machine and publishes a
     * new immutable {@link Sample}. Called under the controller's read
     * lock. No duplicate sample is produced at an unchanged logical
     * time; when the window changed since the latest sample, that
     * sample is recomputed and replaced instead.
     */
    public synchronized void refresh() {
        long time = loader.getCpu().getLogicalTime();
        long window = windowTicks;
        prune(time);
        Sample latest = samples.peekLast();
        if (latest != null && latest.logicalTime == time
                && latest.windowTicks == window) {
            return;
        }
        Sample sample = computeSample(time, window);
        if (latest != null && latest.logicalTime == time) {
            // Same logical time but a different window: replace.
            samples.pollLast();
        }
        samples.addLast(sample);
        while (samples.size() > MAX_SAMPLES) {
            samples.pollFirst();
        }
    }

    /**
     * Drops events that can never fall into any selectable future window:
     * older than {@link #MAX_WINDOW_TICKS}, measured from the current
     * time. The interval is inclusive, so an event exactly at the horizon
     * survives. Increasing the window therefore never loses history that
     * ordinary pruning removed under a smaller window.
     */
    private void prune(long time) {
        long horizon = time - MAX_WINDOW_TICKS;
        while (!events.isEmpty() && events.peekFirst().time < horizon) {
            events.pollFirst();
        }
    }

    private Sample computeSample(long time, long window) {
        long start = Math.max(0, time - window);
        long duration = Math.min(window, Math.max(1, time));
        long globalFaults = 0;
        long globalPages = 0;
        Map<Integer, Set<Integer>> workingSets = new HashMap<>();
        Map<Integer, Long> faultCounts = new HashMap<>();
        // Newest first; events keep their arrival order, which the
        // handler guarantees to be access before fault per translation.
        Iterator<Event> iterator = events.descendingIterator();
        while (iterator.hasNext()) {
            Event event = iterator.next();
            if (event.time < start || event.time > time) {
                continue;
            }
            if (event.fault) {
                globalFaults++;
                faultCounts.merge(event.cr3, 1L, Long::sum);
            } else {
                Set<Integer> pages = workingSets.get(event.cr3);
                if (pages == null) {
                    pages = new HashSet<>();
                    workingSets.put(event.cr3, pages);
                }
                pages.add(event.virtualPage);
            }
        }
        for (Set<Integer> pages : workingSets.values()) {
            globalPages += pages.size();
        }
        List<ProcessStats> processes = new ArrayList<>();
        for (Process process : loader.getKernel().getTable().getAll()) {
            int cr3 = process.getContext().getCr3();
            Set<Integer> pages = workingSets.get(cr3);
            long faults = faultCounts.getOrDefault(cr3, 0L);
            processes.add(new ProcessStats(process.getPid(), cr3,
                    pages == null ? 0 : pages.size(), faults,
                    rate(faults, duration)));
        }
        return new Sample(time, window, globalFaults,
                rate(globalFaults, duration), globalPages, droppedEvents,
                processes);
    }

    private static double rate(long faults, long duration) {
        return faults * 1000.0 / duration;
    }

    /**
     * Returns the current sliding window size.
     *
     * @return the current sliding window in logical ticks, positive
     */
    public synchronized long getWindowTicks() {
        return windowTicks;
    }

    /**
     * Sets the sliding window in logical ticks. The change becomes
     * visible with the next {@link #refresh()}, which recomputes and
     * replaces the latest sample when the logical time is unchanged.
     *
     * @param ticks the new window, from 1 through {@link #MAX_WINDOW_TICKS}
     * @throws IllegalArgumentException if the window is outside that range
     */
    public synchronized void setWindowTicks(long ticks) {
        if (ticks <= 0 || ticks > MAX_WINDOW_TICKS) {
            throw new IllegalArgumentException(
                    "window outside 1.." + MAX_WINDOW_TICKS + ": " + ticks);
        }
        windowTicks = ticks;
    }

    /**
     * Selects the process whose per-process series the view shows.
     *
     * @param pid the process identifier, 0 selects no process (global
     *        only)
     */
    public synchronized void selectProcess(int pid) {
        selectedPid = pid;
    }

    /**
     * Returns the currently selected process identifier.
     *
     * @return the selected process identifier, 0 for none
     */
    public synchronized int getSelectedPid() {
        return selectedPid;
    }

    /**
     * Returns all retained samples as an immutable list.
     *
     * @return the retained samples, oldest first, as an immutable list
     */
    public synchronized List<Sample> getSamples() {
        return List.copyOf(samples);
    }

    /**
     * Returns the most recently published sample.
     *
     * @return the latest sample, or {@code null} if {@link #refresh()}
     *         has not run yet
     */
    public synchronized Sample getLatestSample() {
        return samples.peekLast();
    }

    /**
     * Returns the count of raw events dropped at the capacity bound.
     *
     * @return how many raw events were dropped at the {@link
     *         #MAX_EVENTS} bound
     */
    public synchronized long getDroppedEvents() {
        return droppedEvents;
    }

    /**
     * Serialises every retained sample as CSV (UTF-8 when written with
     * {@link PageFaultExport}, {@link Locale#ROOT} number formatting).
     * Each sample produces one global row with pid 0 and zero as the
     * {@code cr3} sentinel (its working set is the number of distinct
     * {@code (cr3, page)} pairs accessed in the window, so unknown
     * address spaces count too) plus one row per process context known
     * at sample time. Process {@code cr3} values are eight uppercase hex
     * digits.
     *
     * @return the CSV text, always ending with a newline
     */
    public synchronized String toCsv() {
        StringBuilder csv = new StringBuilder();
        csv.append(CSV_HEADER).append('\n');
        for (Sample sample : samples) {
            appendRow(csv, sample, 0, 0, sample.globalWorkingSet,
                    sample.globalFaults, sample.globalRate);
            for (ProcessStats process : sample.processes) {
                appendRow(csv, sample, process.getPid(), process.getCr3(),
                        process.getWorkingSetSize(),
                        process.getFaultsInWindow(),
                        process.getRatePer1000Ticks());
            }
        }
        return csv.toString();
    }

    private static void appendRow(StringBuilder csv, Sample sample,
            int pid, int cr3, long workingSet, long faults, double rate) {
        csv.append(sample.logicalTime).append(',')
                .append(pid).append(',')
                .append(String.format(Locale.ROOT, "%08X", cr3)).append(',')
                .append(workingSet).append(',')
                .append(faults).append(',')
                .append(String.format(Locale.ROOT, "%.3f", rate)).append(',')
                .append(sample.windowTicks).append(',')
                .append(sample.droppedEvents).append('\n');
    }

    /** One recorded raw event, in arrival order. */
    private static final class Event {
        private final int cr3;
        private final int virtualPage;
        private final long time;
        private final boolean fault;

        private Event(int cr3, int virtualPage, long time, boolean fault) {
            this.cr3 = cr3;
            this.virtualPage = virtualPage;
            this.time = time;
            this.fault = fault;
        }
    }

    /**
     * An immutable statistics sample at one logical time: the global
     * fault count and rate of the window plus one {@link ProcessStats}
     * per process context known at sample time.
     */
    public static final class Sample {

        private final long logicalTime;
        private final long windowTicks;
        private final long globalFaults;
        private final double globalRate;
        private final long globalWorkingSet;
        private final long droppedEvents;
        private final List<ProcessStats> processes;

        private Sample(long logicalTime, long windowTicks,
                long globalFaults, double globalRate, long globalWorkingSet,
                long droppedEvents, List<ProcessStats> processes) {
            this.logicalTime = logicalTime;
            this.windowTicks = windowTicks;
            this.globalFaults = globalFaults;
            this.globalRate = globalRate;
            this.globalWorkingSet = globalWorkingSet;
            this.droppedEvents = droppedEvents;
            this.processes = List.copyOf(processes);
        }

        /**
         * Returns the logical time at which this sample was taken.
         *
         * @return the logical time of this sample
         */
        public long getLogicalTime() {
            return logicalTime;
        }

        /**
         * Returns the sliding window size used for this sample.
         *
         * @return the window in ticks this sample was computed with
         */
        public long getWindowTicks() {
            return windowTicks;
        }

        /**
         * Returns the total page-fault count across all address spaces.
         *
         * @return the faults of <em>all</em> address spaces in the
         *         window, including ones that map to no process
         */
        public long getGlobalFaultsInWindow() {
            return globalFaults;
        }

        /**
         * Returns the global page-fault rate per 1000 ticks.
         *
         * @return the global fault rate per 1000 ticks
         */
        public double getGlobalRatePer1000Ticks() {
            return globalRate;
        }

        /**
         * Returns the dropped-event counter value at sample time.
         *
         * @return the dropped-event counter at sample time
         */
        public long getDroppedEvents() {
            return droppedEvents;
        }

        /**
         * Returns the per-process statistics known at sample time.
         *
         * @return the per-process statistics, one entry per process
         *         context known at sample time, oldest process first
         */
        public List<ProcessStats> getProcesses() {
            return processes;
        }

        /**
         * Looks up the statistics of a single process by identifier.
         *
         * @param pid the process identifier
         * @return the statistics of that process, or {@code null} if
         *         no process context with this pid existed at sample
         *         time
         */
        public ProcessStats getProcess(int pid) {
            for (ProcessStats process : processes) {
                if (process.getPid() == pid) {
                    return process;
                }
            }
            return null;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Sample)) {
                return false;
            }
            Sample sample = (Sample) other;
            return logicalTime == sample.logicalTime
                    && windowTicks == sample.windowTicks
                    && globalFaults == sample.globalFaults
                    && Double.compare(globalRate, sample.globalRate) == 0
                    && globalWorkingSet == sample.globalWorkingSet
                    && droppedEvents == sample.droppedEvents
                    && processes.equals(sample.processes);
        }

        @Override
        public int hashCode() {
            return Long.hashCode(logicalTime) * 31
                    + processes.hashCode();
        }

        @Override
        public String toString() {
            return "Sample[t=" + logicalTime + ", window=" + windowTicks
                    + ", globalFaults=" + globalFaults + "]";
        }
    }

    /**
     * Immutable per-process statistics of one {@link Sample}: the
     * working-set size and the fault count and rate of the window for
     * the process address space.
     */
    public static final class ProcessStats {

        private final int pid;
        private final int cr3;
        private final int workingSetSize;
        private final long faultsInWindow;
        private final double ratePer1000Ticks;

        private ProcessStats(int pid, int cr3, int workingSetSize,
                long faultsInWindow, double ratePer1000Ticks) {
            this.pid = pid;
            this.cr3 = cr3;
            this.workingSetSize = workingSetSize;
            this.faultsInWindow = faultsInWindow;
            this.ratePer1000Ticks = ratePer1000Ticks;
        }

        /**
         * Returns the process identifier.
         *
         * @return the process identifier
         */
        public int getPid() {
            return pid;
        }

        /**
         * Returns the page-directory base register of the process.
         *
         * @return the page-directory base ({@code cr3}) of the process
         */
        public int getCr3() {
            return cr3;
        }

        /**
         * Returns the count of distinct virtual pages accessed.
         *
         * @return the distinct virtual pages accessed in the window
         */
        public int getWorkingSetSize() {
            return workingSetSize;
        }

        /**
         * Returns the page-fault count of this address space.
         *
         * @return the page faults of this address space in the window
         */
        public long getFaultsInWindow() {
            return faultsInWindow;
        }

        /**
         * Returns the page-fault rate per 1000 ticks.
         *
         * @return the fault rate per 1000 ticks
         */
        public double getRatePer1000Ticks() {
            return ratePer1000Ticks;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof ProcessStats)) {
                return false;
            }
            ProcessStats stats = (ProcessStats) other;
            return pid == stats.pid && cr3 == stats.cr3
                    && workingSetSize == stats.workingSetSize
                    && faultsInWindow == stats.faultsInWindow
                    && Double.compare(ratePer1000Ticks,
                            stats.ratePer1000Ticks) == 0;
        }

        @Override
        public int hashCode() {
            return pid * 31 + cr3;
        }

        @Override
        public String toString() {
            return "ProcessStats[pid=" + pid + ", workingSet="
                    + workingSetSize + ", faults=" + faultsInWindow + "]";
        }
    }
}
