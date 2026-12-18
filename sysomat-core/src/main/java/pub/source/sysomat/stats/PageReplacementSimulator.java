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
package pub.source.sysomat.stats;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import pub.source.sysomat.kernel.ReplacementStrategy;

/**
 * Headless simulator for the page replacement strategies of task T8.2
 * (AGENTS.md section 3.3). It replays a reference string of virtual
 * page numbers against a pool of {@code frameCount} frames and reports
 * which references caused a page fault, so the statistics module can
 * show the page fault rate per strategy and the Belady experiment (page
 * faults over the frame count, {@link #curve}).
 *
 * <p>The simulator is pure: it keeps no state between calls, uses no
 * wall-clock time and performs no I/O. Page numbers are non-negative;
 * the frames start empty and are filled in ascending index order.</p>
 *
 * <p>Semantics per {@link ReplacementStrategy}:</p>
 * <ul>
 * <li>{@code FIFO} evicts the longest-loaded page; a hit does not
 * change the eviction order.</li>
 * <li>{@code LRU} evicts the least recently used page; every hit
 * refreshes the recency of the hit page.</li>
 * <li>{@code CLOCK} scans the frames with a hand that starts at frame
 * index 0. A newly loaded page starts with its accessed bit set, a hit
 * sets the accessed bit of the hit frame. On replacement the hand
 * clears a set accessed bit and advances; it replaces the page in a
 * frame whose accessed bit is clear and advances to the next frame.</li>
 * </ul>
 */
public final class PageReplacementSimulator {

    private PageReplacementSimulator() {
    }

    /**
     * Replays the reference string against a pool of {@code frameCount}
     * frames using the given strategy.
     *
     * @param references the referenced virtual page numbers, in access
     *        order; must not be {@code null} and must not contain
     *        negative page numbers
     * @param frameCount the number of available frames, at least 1
     * @param strategy the replacement strategy, must not be {@code null}
     * @return the fault count and the per-reference fault flags
     * @throws IllegalArgumentException if an argument is invalid
     */
    public static Result simulate(int[] references, int frameCount, ReplacementStrategy strategy) {
        validateReferences(references);
        if (frameCount < 1) {
            throw new IllegalArgumentException("frameCount must be at least 1: " + frameCount);
        }
        if (strategy == null) {
            throw new IllegalArgumentException("strategy must not be null");
        }
        return switch (strategy) {
            case FIFO -> simulateFifo(references, frameCount);
            case LRU -> simulateLru(references, frameCount);
            case CLOCK -> simulateClock(references, frameCount);
        };
    }

    /**
     * Counts the page faults of the reference string for the given frame
     * count and strategy.
     *
     * @param references the referenced virtual page numbers, in access
     *        order; must not be {@code null} and must not contain
     *        negative page numbers
     * @param frameCount the number of available frames, at least 1
     * @param strategy the replacement strategy, must not be {@code null}
     * @return the number of references that caused a page fault
     * @throws IllegalArgumentException if an argument is invalid
     */
    public static long countPageFaults(int[] references, int frameCount,
            ReplacementStrategy strategy) {
        return simulate(references, frameCount, strategy).getPageFaultCount();
    }

    /**
     * Computes the Belady curve: the page fault count for every frame
     * count from 1 to {@code maxFrameCount}.
     *
     * @param references the referenced virtual page numbers, in access
     *        order; must not be {@code null} and must not contain
     *        negative page numbers
     * @param maxFrameCount the largest frame count to simulate, at
     *        least 1
     * @param strategy the replacement strategy, must not be {@code null}
     * @return an immutable list with one point per frame count, ordered
     *         by ascending frame count
     * @throws IllegalArgumentException if an argument is invalid
     */
    public static List<CurvePoint> curve(int[] references, int maxFrameCount,
            ReplacementStrategy strategy) {
        validateReferences(references);
        if (maxFrameCount < 1) {
            throw new IllegalArgumentException("maxFrameCount must be at least 1: " + maxFrameCount);
        }
        if (strategy == null) {
            throw new IllegalArgumentException("strategy must not be null");
        }
        List<CurvePoint> points = new ArrayList<>(maxFrameCount);
        for (int frameCount = 1; frameCount <= maxFrameCount; frameCount++) {
            points.add(new CurvePoint(frameCount,
                    countPageFaults(references, frameCount, strategy)));
        }
        return List.copyOf(points);
    }

    private static void validateReferences(int[] references) {
        if (references == null) {
            throw new IllegalArgumentException("references must not be null");
        }
        for (int page : references) {
            if (page < 0) {
                throw new IllegalArgumentException("page numbers must not be negative: " + page);
            }
        }
    }

    /** @return the index of the frame holding {@code page}, or -1 */
    private static int findFrame(int[] frames, int page) {
        for (int index = 0; index < frames.length; index++) {
            if (frames[index] == page) {
                return index;
            }
        }
        return -1;
    }

    private static Result simulateFifo(int[] references, int frameCount) {
        int[] frames = new int[frameCount];
        Arrays.fill(frames, -1);
        boolean[] faults = new boolean[references.length];
        long faultCount = 0;
        int loaded = 0;
        int oldest = 0;
        for (int index = 0; index < references.length; index++) {
            int page = references[index];
            if (findFrame(frames, page) >= 0) {
                continue;
            }
            faults[index] = true;
            faultCount++;
            if (loaded < frameCount) {
                frames[loaded] = page;
                loaded++;
            } else {
                frames[oldest] = page;
                oldest = (oldest + 1) % frameCount;
            }
        }
        return new Result(faultCount, faults);
    }

    private static Result simulateLru(int[] references, int frameCount) {
        int[] frames = new int[frameCount];
        Arrays.fill(frames, -1);
        long[] lastUsed = new long[frameCount];
        boolean[] faults = new boolean[references.length];
        long faultCount = 0;
        int loaded = 0;
        for (int index = 0; index < references.length; index++) {
            int page = references[index];
            int frame = findFrame(frames, page);
            if (frame >= 0) {
                lastUsed[frame] = index;
                continue;
            }
            faults[index] = true;
            faultCount++;
            if (loaded < frameCount) {
                frames[loaded] = page;
                lastUsed[loaded] = index;
                loaded++;
            } else {
                int victim = 0;
                for (int candidate = 1; candidate < frameCount; candidate++) {
                    if (lastUsed[candidate] < lastUsed[victim]) {
                        victim = candidate;
                    }
                }
                frames[victim] = page;
                lastUsed[victim] = index;
            }
        }
        return new Result(faultCount, faults);
    }

    private static Result simulateClock(int[] references, int frameCount) {
        int[] frames = new int[frameCount];
        Arrays.fill(frames, -1);
        boolean[] accessed = new boolean[frameCount];
        boolean[] faults = new boolean[references.length];
        long faultCount = 0;
        int loaded = 0;
        int hand = 0;
        for (int index = 0; index < references.length; index++) {
            int page = references[index];
            int frame = findFrame(frames, page);
            if (frame >= 0) {
                accessed[frame] = true;
                continue;
            }
            faults[index] = true;
            faultCount++;
            if (loaded < frameCount) {
                frames[loaded] = page;
                accessed[loaded] = true;
                loaded++;
                continue;
            }
            while (true) {
                if (accessed[hand]) {
                    accessed[hand] = false;
                    hand = (hand + 1) % frameCount;
                } else {
                    frames[hand] = page;
                    accessed[hand] = true;
                    hand = (hand + 1) % frameCount;
                    break;
                }
            }
        }
        return new Result(faultCount, faults);
    }

    /**
     * The outcome of one {@link #simulate} run: the total page fault
     * count and, for every reference index, whether that reference
     * caused a page fault.
     */
    public static final class Result {

        private final long pageFaultCount;
        private final boolean[] faults;

        private Result(long pageFaultCount, boolean[] faults) {
            this.pageFaultCount = pageFaultCount;
            this.faults = faults.clone();
        }

        /** @return the total number of page faults of the run */
        public long getPageFaultCount() {
            return pageFaultCount;
        }

        /**
         * @param referenceIndex the index into the simulated reference
         *        string
         * @return whether the reference at that index caused a page fault
         * @throws IndexOutOfBoundsException if the index is outside the
         *         reference string
         */
        public boolean wasFault(int referenceIndex) {
            return faults[referenceIndex];
        }
    }

    /**
     * One point of the Belady curve computed by {@link #curve}: the page
     * fault count observed with a given number of frames.
     */
    public static final class CurvePoint {

        private final int frameCount;
        private final long pageFaultCount;

        private CurvePoint(int frameCount, long pageFaultCount) {
            this.frameCount = frameCount;
            this.pageFaultCount = pageFaultCount;
        }

        /** @return the number of frames this point was simulated with */
        public int getFrameCount() {
            return frameCount;
        }

        /** @return the page fault count at this frame count */
        public long getPageFaultCount() {
            return pageFaultCount;
        }
    }
}
