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

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import pub.source.sysomat.kernel.ReplacementStrategy;
import pub.source.sysomat.stats.PageReplacementSimulator;
import pub.source.sysomat.stats.PageReplacementSimulator.CurvePoint;

/**
 * Headless view model of the Belady experiment (task T8.2, AGENTS.md
 * section 3.3): the user enters a reference string of virtual page
 * numbers and a maximum frame count, and the model computes the page
 * fault curve (faults over frame count) for all three replacement
 * strategies {@link ReplacementStrategy#FIFO},
 * {@link ReplacementStrategy#LRU} and {@link ReplacementStrategy#CLOCK}
 * via the headless {@link PageReplacementSimulator} of the core module.
 *
 * <p>The default reference string is the acceptance sequence of
 * TASKS.md T8.2, which exhibits the Belady anomaly: FIFO faults increase
 * from 9 (3 frames) to 10 (4 frames) while LRU decreases from 10 to 8.</p>
 *
 * <p>The model is pure and headless: it keeps no Swing state, uses no
 * wall-clock time and performs no I/O, so the behaviour is unit-testable
 * without a display (AGENTS.md section 7). Input validation happens in
 * the setters, which throw {@link IllegalArgumentException} and leave
 * the previous valid state untouched; {@link #run()} therefore never
 * fails.</p>
 */
public final class BeladyModel {

    /**
     * The reference string the experiment starts with: the acceptance
     * sequence of TASKS.md T8.2 (Belady anomaly for FIFO).
     */
    public static final String DEFAULT_REFERENCE_TEXT = "1,2,3,4,1,2,5,1,2,3,4,5";

    /** The largest frame count the experiment starts with. */
    public static final int DEFAULT_MAX_FRAMES = 6;

    private String referenceText = DEFAULT_REFERENCE_TEXT;
    private int[] references = parse(DEFAULT_REFERENCE_TEXT);
    private int maxFrameCount = DEFAULT_MAX_FRAMES;
    private Result result;

    /**
     * Creates a model with the default reference string
     * ({@link #DEFAULT_REFERENCE_TEXT}) and the default maximum frame
     * count ({@link #DEFAULT_MAX_FRAMES}). No curve is computed yet;
     * {@link #getResult()} returns {@code null} until {@link #run()} has
     * been called.
     */
    public BeladyModel() {
    }

    /**
     * @return the reference text as the user entered it, never
     *         {@code null}
     */
    public String getReferenceText() {
        return referenceText;
    }

    /**
     * Sets a new reference text. The text is a list of non-negative
     * page numbers separated by commas, semicolons and/or whitespace;
     * runs of separators count as one separator.
     *
     * @param text the new reference text, not {@code null}
     * @throws IllegalArgumentException if the text is {@code null},
     *         empty, contains no page number or contains a token that
     *         is not a non-negative integer that fits into an
     *         {@code int}; the previous state remains unchanged
     */
    public void setReferenceText(String text) {
        int[] parsed = parse(text);
        referenceText = text;
        references = parsed;
    }

    /**
     * @return a copy of the parsed reference string, never {@code null}
     */
    public int[] getReferences() {
        return references.clone();
    }

    /**
     * @return the largest frame count simulated by {@link #run()}
     */
    public int getMaxFrameCount() {
        return maxFrameCount;
    }

    /**
     * Sets the largest frame count simulated by {@link #run()}.
     *
     * @param newMaxFrameCount the new maximum frame count, at least 1
     * @throws IllegalArgumentException if the value is less than 1; the
     *         previous state remains unchanged
     */
    public void setMaxFrameCount(int newMaxFrameCount) {
        if (newMaxFrameCount < 1) {
            throw new IllegalArgumentException(
                    "maxFrameCount must be at least 1: " + newMaxFrameCount);
        }
        maxFrameCount = newMaxFrameCount;
    }

    /**
     * Computes the Belady curve of all three replacement strategies for
     * the current reference string and frame counts 1 to
     * {@link #getMaxFrameCount()} and stores the outcome as an
     * immutable {@link Result}.
     */
    public void run() {
        Map<ReplacementStrategy, List<CurvePoint>> curves =
                new EnumMap<>(ReplacementStrategy.class);
        for (ReplacementStrategy strategy : ReplacementStrategy.values()) {
            curves.put(strategy, PageReplacementSimulator.curve(
                    references, maxFrameCount, strategy));
        }
        result = new Result(maxFrameCount, curves);
    }

    /**
     * @return the result of the last {@link #run()}, or {@code null} if
     *         {@link #run()} has not been called yet
     */
    public Result getResult() {
        return result;
    }

    /**
     * Parses a reference text into page numbers. Separators are commas,
     * semicolons and whitespace; empty tokens between separators are
     * ignored, but every remaining token must consist of ASCII digits
     * only and fit into an {@code int}.
     *
     * @param text the text to parse
     * @return the parsed page numbers, at least one
     * @throws IllegalArgumentException if the text is {@code null},
     *         blank, contains no page number or contains an invalid
     *         token
     */
    static int[] parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("reference text must not be null");
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("reference text must not be empty");
        }
        List<Integer> pages = new ArrayList<>();
        for (String token : trimmed.split("[,\\s;]+")) {
            if (token.isEmpty()) {
                continue;
            }
            if (!token.chars().allMatch(c -> c >= '0' && c <= '9')) {
                throw new IllegalArgumentException(
                        "not a non-negative page number: " + token);
            }
            try {
                pages.add(Integer.valueOf(token));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                        "page number out of int range: " + token);
            }
        }
        if (pages.isEmpty()) {
            throw new IllegalArgumentException(
                    "reference text contains no page numbers");
        }
        int[] parsed = new int[pages.size()];
        for (int index = 0; index < parsed.length; index++) {
            parsed[index] = pages.get(index);
        }
        return parsed;
    }

    /**
     * The immutable outcome of one {@link BeladyModel#run()}: the
     * Belady curve (one {@link CurvePoint} per frame count from 1 to
     * the maximum frame count) of each of the three replacement
     * strategies.
     */
    public static final class Result {

        private final int maxFrameCount;
        private final Map<ReplacementStrategy, List<CurvePoint>> curves;

        private Result(int maxFrameCount,
                Map<ReplacementStrategy, List<CurvePoint>> curves) {
            this.maxFrameCount = maxFrameCount;
            this.curves = new EnumMap<>(ReplacementStrategy.class);
            curves.forEach((strategy, points) ->
                    this.curves.put(strategy, List.copyOf(points)));
        }

        /**
         * @return the largest frame count of this result, at least 1
         */
        public int getMaxFrameCount() {
            return maxFrameCount;
        }

        /**
         * @param strategy the replacement strategy, not {@code null}
         * @return the immutable curve of the strategy: one point per
         *         frame count from 1 to {@link #getMaxFrameCount()},
         *         ordered by ascending frame count
         * @throws IllegalArgumentException if the strategy is
         *         {@code null}
         */
        public List<CurvePoint> getPoints(ReplacementStrategy strategy) {
            if (strategy == null) {
                throw new IllegalArgumentException("strategy must not be null");
            }
            return curves.get(strategy);
        }

        /**
         * @param strategy   the replacement strategy, not {@code null}
         * @param frameCount the frame count, between 1 and
         *        {@link #getMaxFrameCount()}
         * @return the page fault count of the strategy at that frame
         *         count
         * @throws IllegalArgumentException if the strategy is
         *         {@code null} or no curve point exists for the frame
         *         count
         */
        public long getPageFaults(ReplacementStrategy strategy, int frameCount) {
            for (CurvePoint point : getPoints(strategy)) {
                if (point.getFrameCount() == frameCount) {
                    return point.getPageFaultCount();
                }
            }
            throw new IllegalArgumentException(
                    "no curve point for frame count " + frameCount);
        }
    }
}
