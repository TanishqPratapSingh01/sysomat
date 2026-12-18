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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pub.source.sysomat.stats.PageReplacementSimulator.countPageFaults;
import static pub.source.sysomat.stats.PageReplacementSimulator.curve;
import static pub.source.sysomat.stats.PageReplacementSimulator.simulate;

import java.util.List;
import org.junit.jupiter.api.Test;
import pub.source.sysomat.kernel.ReplacementStrategy;
import pub.source.sysomat.stats.PageReplacementSimulator.CurvePoint;
import pub.source.sysomat.stats.PageReplacementSimulator.Result;

/**
 * Tests for the headless page replacement simulator of task T8.2: the
 * required reference counts of the task list (FIFO 9/10 and LRU 10/8
 * faults at 3/4 frames on the classic reference string, which exposes
 * the Belady anomaly), a hand-derived Clock golden trace, argument
 * validation and the Belady curve.
 *
 * <p>All expected fault patterns were derived by hand from the strategy
 * semantics and cross-checked with an independent reference
 * implementation; {@code F} marks a page fault, {@code .} a hit.</p>
 */
class PageReplacementSimulatorTest {

    /** The classic reference string of the T8.2 acceptance criterion. */
    private static final int[] REFERENCES = {1, 2, 3, 4, 1, 2, 5, 1, 2, 3, 4, 5};

    /**
     * Asserts the per-reference fault flags and the total fault count
     * against a pattern string of {@code F} (fault) and {@code .} (hit).
     */
    private static void assertFaults(Result result, String pattern) {
        long expectedCount = 0;
        for (int index = 0; index < pattern.length(); index++) {
            char mark = pattern.charAt(index);
            assertTrue(mark == 'F' || mark == '.', "pattern uses only F and .");
            if (mark == 'F') {
                expectedCount++;
            }
            assertEquals(mark == 'F', result.wasFault(index), "reference index " + index);
        }
        assertEquals(expectedCount, result.getPageFaultCount());
    }

    @Test
    void fifoMatchesRequiredReferenceCounts() {
        assertEquals(9, countPageFaults(REFERENCES, 3, ReplacementStrategy.FIFO));
        assertEquals(10, countPageFaults(REFERENCES, 4, ReplacementStrategy.FIFO));
        assertFaults(simulate(REFERENCES, 3, ReplacementStrategy.FIFO), "FFFFFFF..FF.");
        assertFaults(simulate(REFERENCES, 4, ReplacementStrategy.FIFO), "FFFF..FFFFFF");
    }

    @Test
    void lruMatchesRequiredReferenceCountsAndShowsBeladyAnomaly() {
        assertEquals(10, countPageFaults(REFERENCES, 3, ReplacementStrategy.LRU));
        assertEquals(8, countPageFaults(REFERENCES, 4, ReplacementStrategy.LRU));
        assertFaults(simulate(REFERENCES, 3, ReplacementStrategy.LRU), "FFFFFFF..FFF");
        assertFaults(simulate(REFERENCES, 4, ReplacementStrategy.LRU), "FFFF..F..FFF");
        // The Belady anomaly: LRU improves with more frames while FIFO
        // gets worse on the same reference string.
        assertTrue(countPageFaults(REFERENCES, 4, ReplacementStrategy.LRU)
                < countPageFaults(REFERENCES, 3, ReplacementStrategy.LRU));
        assertTrue(countPageFaults(REFERENCES, 4, ReplacementStrategy.FIFO)
                > countPageFaults(REFERENCES, 3, ReplacementStrategy.FIFO));
    }

    @Test
    void clockMatchesClassicReferenceString() {
        assertEquals(9, countPageFaults(REFERENCES, 3, ReplacementStrategy.CLOCK));
        assertEquals(10, countPageFaults(REFERENCES, 4, ReplacementStrategy.CLOCK));
        assertFaults(simulate(REFERENCES, 3, ReplacementStrategy.CLOCK), "FFFFFFF..FF.");
        assertFaults(simulate(REFERENCES, 4, ReplacementStrategy.CLOCK), "FFFF..FFFFFF");
    }

    @Test
    void clockGoldenSequenceMatchesHandDerivedTrace() {
        // Hand-derived CLOCK trace for 1,2,3,4,2,1,2 with 3 frames
        // (hand starts at frame 0, free frames are filled in ascending
        // index order, newly loaded pages have A=1, a hit sets A=1; on
        // replacement a set A bit is cleared and the hand advances, a
        // clear A bit is replaced and the hand advances to the next
        // frame):
        //   ref 1: fault, load frame 0         -> [1(A=1), -, -]     hand=0
        //   ref 2: fault, load frame 1         -> [1(1), 2(1), -]    hand=0
        //   ref 3: fault, load frame 2         -> [1(1), 2(1), 3(1)] hand=0
        //   ref 4: fault, hand clears the A bits of frames 0, 1, 2
        //          (hand wraps 0->1->2->0) and replaces frame 0
        //                                   -> [4(1), 2(0), 3(0)] hand=1
        //   ref 2: hit in frame 1, sets A=1    -> [4(1), 2(1), 3(0)] hand=1
        //   ref 1: fault, hand clears the A bit of frame 1 and
        //          replaces frame 2 (A=0)      -> [4(1), 2(0), 1(1)] hand=0
        //   ref 2: hit in frame 1, sets A=1    -> [4(1), 2(1), 1(1)] hand=0
        // Total: 5 faults at reference indices 0, 1, 2, 3, 5.
        int[] references = {1, 2, 3, 4, 2, 1, 2};
        assertFaults(simulate(references, 3, ReplacementStrategy.CLOCK), "FFFF.F.");
        // The same string distinguishes the strategies: FIFO evicts the
        // longest-loaded page 2 at index 5 and faults again at index 6,
        // and without the A bit refresh on a hit CLOCK would evict page 2
        // at index 5 as well.
        assertFaults(simulate(references, 3, ReplacementStrategy.FIFO), "FFFF.FF");
        assertEquals(6, countPageFaults(references, 3, ReplacementStrategy.FIFO));
        assertEquals(5, countPageFaults(references, 3, ReplacementStrategy.CLOCK));
    }

    @Test
    void resultReportsFaultCountAndPerReferenceFlags() {
        Result result = simulate(REFERENCES, 3, ReplacementStrategy.FIFO);
        assertEquals(9, result.getPageFaultCount());
        int flagged = 0;
        for (int index = 0; index < REFERENCES.length; index++) {
            if (result.wasFault(index)) {
                flagged++;
            }
        }
        assertEquals(9, flagged);
        assertEquals(result.getPageFaultCount(),
                countPageFaults(REFERENCES, 3, ReplacementStrategy.FIFO));
    }

    @Test
    void wasFaultRejectsIndexesOutsideTheReferenceString() {
        Result result = simulate(REFERENCES, 3, ReplacementStrategy.FIFO);
        assertThrows(IndexOutOfBoundsException.class, () -> result.wasFault(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> result.wasFault(REFERENCES.length));
    }

    @Test
    void singleFrameFaultsOnEveryReferenceWithoutRepeat() {
        for (ReplacementStrategy strategy : ReplacementStrategy.values()) {
            assertEquals(12, countPageFaults(REFERENCES, 1, strategy));
            assertEquals(1, countPageFaults(new int[] {7, 7, 7}, 2, strategy));
        }
    }

    @Test
    void emptyReferenceStringProducesNoFaults() {
        for (ReplacementStrategy strategy : ReplacementStrategy.values()) {
            assertEquals(0, simulate(new int[0], 3, strategy).getPageFaultCount());
            assertEquals(0, countPageFaults(new int[0], 3, strategy));
            for (CurvePoint point : curve(new int[0], 2, strategy)) {
                assertEquals(0, point.getPageFaultCount());
            }
        }
    }

    @Test
    void nullArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> simulate(null, 3, ReplacementStrategy.FIFO));
        assertThrows(IllegalArgumentException.class,
                () -> simulate(REFERENCES, 3, null));
        assertThrows(IllegalArgumentException.class,
                () -> countPageFaults(null, 3, ReplacementStrategy.FIFO));
        assertThrows(IllegalArgumentException.class,
                () -> countPageFaults(REFERENCES, 3, null));
        assertThrows(IllegalArgumentException.class,
                () -> curve(null, 4, ReplacementStrategy.FIFO));
        assertThrows(IllegalArgumentException.class,
                () -> curve(REFERENCES, 4, null));
    }

    @Test
    void negativePageNumbersAreRejected() {
        int[] references = {1, -2, 3};
        assertThrows(IllegalArgumentException.class,
                () -> simulate(references, 3, ReplacementStrategy.FIFO));
        assertThrows(IllegalArgumentException.class,
                () -> countPageFaults(references, 3, ReplacementStrategy.LRU));
        assertThrows(IllegalArgumentException.class,
                () -> curve(references, 4, ReplacementStrategy.CLOCK));
    }

    @Test
    void invalidFrameCountsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> simulate(REFERENCES, 0, ReplacementStrategy.FIFO));
        assertThrows(IllegalArgumentException.class,
                () -> simulate(REFERENCES, -1, ReplacementStrategy.FIFO));
        assertThrows(IllegalArgumentException.class,
                () -> countPageFaults(REFERENCES, 0, ReplacementStrategy.LRU));
        assertThrows(IllegalArgumentException.class,
                () -> curve(REFERENCES, 0, ReplacementStrategy.CLOCK));
        assertThrows(IllegalArgumentException.class,
                () -> curve(REFERENCES, -3, ReplacementStrategy.CLOCK));
    }

    @Test
    void curveCoversEveryFrameCountFromOneToMax() {
        assertCurve(curve(REFERENCES, 4, ReplacementStrategy.FIFO),
                new long[] {12, 12, 9, 10});
        assertCurve(curve(REFERENCES, 4, ReplacementStrategy.LRU),
                new long[] {12, 12, 10, 8});
        assertCurve(curve(REFERENCES, 4, ReplacementStrategy.CLOCK),
                new long[] {12, 12, 9, 10});
    }

    private static void assertCurve(List<CurvePoint> points, long[] expectedCounts) {
        assertEquals(expectedCounts.length, points.size());
        for (int index = 0; index < expectedCounts.length; index++) {
            assertEquals(index + 1, points.get(index).getFrameCount());
            assertEquals(expectedCounts[index], points.get(index).getPageFaultCount());
        }
    }

    @Test
    void curvePointsMatchSingleSimulations() {
        for (ReplacementStrategy strategy : ReplacementStrategy.values()) {
            List<CurvePoint> points = curve(REFERENCES, 4, strategy);
            for (CurvePoint point : points) {
                assertEquals(countPageFaults(REFERENCES, point.getFrameCount(), strategy),
                        point.getPageFaultCount());
            }
        }
    }

    @Test
    void curveIsImmutable() {
        List<CurvePoint> points = curve(REFERENCES, 2, ReplacementStrategy.FIFO);
        assertThrows(UnsupportedOperationException.class,
                () -> points.add(points.get(0)));
    }
}
