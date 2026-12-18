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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import pub.source.sysomat.kernel.ReplacementStrategy;
import pub.source.sysomat.stats.PageReplacementSimulator;
import pub.source.sysomat.stats.PageReplacementSimulator.CurvePoint;

/**
 * Tests for the headless {@link BeladyModel}: the default experiment,
 * the Belady anomaly acceptance counts of TASKS.md T8.2 (FIFO 9/10 and
 * LRU 10/8 at 3/4 frames), reference text parsing and validation, and
 * the curve points for every frame count of every strategy.
 */
class BeladyModelTest {

    @Test
    @DisplayName("defaults: acceptance reference string, 6 frames, no result yet")
    void defaults() {
        BeladyModel model = new BeladyModel();
        assertEquals("1,2,3,4,1,2,5,1,2,3,4,5", model.getReferenceText());
        assertEquals(6, model.getMaxFrameCount());
        assertArrayEquals(new int[] {1, 2, 3, 4, 1, 2, 5, 1, 2, 3, 4, 5},
                model.getReferences());
        assertNull(model.getResult(), "run() has not been called yet");
    }

    @Test
    @DisplayName("Belady anomaly: FIFO 9/10 and LRU 10/8 at 3/4 frames")
    void beladyAnomalyCounts() {
        BeladyModel model = new BeladyModel();
        model.setMaxFrameCount(4);
        model.run();
        BeladyModel.Result result = model.getResult();
        assertEquals(9, result.getPageFaults(ReplacementStrategy.FIFO, 3));
        assertEquals(10, result.getPageFaults(ReplacementStrategy.FIFO, 4),
                "FIFO shows the Belady anomaly: more frames, more faults");
        assertEquals(10, result.getPageFaults(ReplacementStrategy.LRU, 3));
        assertEquals(8, result.getPageFaults(ReplacementStrategy.LRU, 4));
    }

    @Test
    @DisplayName("reference text parses comma, semicolon and whitespace separators")
    void parsingMixedSeparators() {
        BeladyModel model = new BeladyModel();
        model.setReferenceText("1 2;3,4\n5\t1 ;; 2");
        assertArrayEquals(new int[] {1, 2, 3, 4, 5, 1, 2},
                model.getReferences());
        assertEquals("1 2;3,4\n5\t1 ;; 2", model.getReferenceText(),
                "the raw text is kept for the input field");
    }

    @Test
    @DisplayName("invalid reference texts are rejected and leave the state unchanged")
    void parsingRejectsInvalidText() {
        BeladyModel model = new BeladyModel();
        int[] before = model.getReferences();
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText(null));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText(""));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText("   \n\t "));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText(", ; ,"));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText("1,2,x"));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText("-1"));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText("+1"));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText("1.5"));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText("0x1A"));
        assertThrows(IllegalArgumentException.class,
                () -> model.setReferenceText("99999999999"));
        assertArrayEquals(before, model.getReferences(),
                "a rejected text must not change the parsed references");
        assertEquals("1,2,3,4,1,2,5,1,2,3,4,5", model.getReferenceText());
    }

    @Test
    @DisplayName("max frame count must be at least 1")
    void maxFrameCountValidation() {
        BeladyModel model = new BeladyModel();
        assertThrows(IllegalArgumentException.class,
                () -> model.setMaxFrameCount(0));
        assertThrows(IllegalArgumentException.class,
                () -> model.setMaxFrameCount(-3));
        assertEquals(6, model.getMaxFrameCount());
        model.setMaxFrameCount(1);
        assertEquals(1, model.getMaxFrameCount());
    }

    @Test
    @DisplayName("curve has one point per frame count for every strategy")
    void curvePointsForEveryFrameCount() {
        BeladyModel model = new BeladyModel();
        model.setMaxFrameCount(6);
        model.run();
        BeladyModel.Result result = model.getResult();
        int[] references = model.getReferences();
        assertEquals(6, result.getMaxFrameCount());
        for (ReplacementStrategy strategy : ReplacementStrategy.values()) {
            List<CurvePoint> points = result.getPoints(strategy);
            assertEquals(6, points.size(),
                    "one point per frame count for " + strategy);
            for (int index = 0; index < points.size(); index++) {
                CurvePoint point = points.get(index);
                int frameCount = index + 1;
                assertEquals(frameCount, point.getFrameCount());
                long expected = PageReplacementSimulator.countPageFaults(
                        references, frameCount, strategy);
                assertEquals(expected, point.getPageFaultCount(),
                        strategy + " at " + frameCount + " frames");
                assertEquals(expected,
                        result.getPageFaults(strategy, frameCount));
            }
        }
    }

    @Test
    @DisplayName("result is immutable and rejects unknown frame counts")
    void resultIsImmutable() {
        BeladyModel model = new BeladyModel();
        model.setMaxFrameCount(2);
        model.run();
        BeladyModel.Result result = model.getResult();
        assertThrows(UnsupportedOperationException.class,
                () -> result.getPoints(ReplacementStrategy.FIFO).clear());
        assertThrows(IllegalArgumentException.class,
                () -> result.getPoints(null));
        assertThrows(IllegalArgumentException.class,
                () -> result.getPageFaults(ReplacementStrategy.FIFO, 0));
        assertThrows(IllegalArgumentException.class,
                () -> result.getPageFaults(ReplacementStrategy.FIFO, 3));
        assertThrows(IllegalArgumentException.class,
                () -> result.getPageFaults(null, 1));
    }

    @Test
    @DisplayName("run() recomputes from the current inputs")
    void runRecomputes() {
        BeladyModel model = new BeladyModel();
        model.setReferenceText("7,7,7");
        model.setMaxFrameCount(2);
        model.run();
        BeladyModel.Result result = model.getResult();
        assertEquals(1, result.getPageFaults(ReplacementStrategy.FIFO, 1));
        assertEquals(1, result.getPageFaults(ReplacementStrategy.LRU, 2));
        assertEquals(2, result.getMaxFrameCount());
    }
}
