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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The physical frame pool of task T3.3 (AGENTS.md section 3.3): the
 * frames the page-fault handler may load pages into. Pinned pages
 * (code and stack by default) live in fixed frames outside the pool
 * and are never managed here.
 *
 * <p>The pool hands out free frames in FIFO order and takes them back
 * in FIFO order, so a frame that was released first is reused first.
 * The pool is pure bookkeeping: it never touches memory or page tables;
 * the {@link PageFaultHandler} moves the data.</p>
 */
public class FramePool {

    private final int firstFrame;
    private final int frameCount;
    private final ArrayDeque<Integer> freeFrames = new ArrayDeque<>();
    private final boolean[] allocated;

    /**
     * @param firstFrame the physical address of the first pool frame,
     *            page aligned and non-negative
     * @param frameCount the number of pool frames, at least 1
     * @throws IllegalArgumentException if the arguments are invalid
     */
    public FramePool(int firstFrame, int frameCount) {
        if (firstFrame < 0 || (firstFrame & 0xFFF) != 0) {
            throw new IllegalArgumentException(
                    "first frame must be page aligned: " + firstFrame);
        }
        if (frameCount < 1) {
            throw new IllegalArgumentException(
                    "frame count must be positive: " + frameCount);
        }
        this.firstFrame = firstFrame;
        this.frameCount = frameCount;
        this.allocated = new boolean[frameCount];
        for (int i = 0; i < frameCount; i++) {
            freeFrames.addLast(firstFrame + i * 0x1000);
        }
    }

    /**
     * Takes the next free frame.
     *
     * @return the frame address, or {@code -1} when no frame is free
     */
    public int acquire() {
        Integer frame = freeFrames.pollFirst();
        if (frame == null) {
            return -1;
        }
        allocated[indexOf(frame)] = true;
        return frame;
    }

    /**
     * Returns one frame to the pool.
     *
     * @param frame a pool frame that is currently allocated
     * @throws IllegalArgumentException if the frame is not a pool frame
     *             or is not allocated
     */
    public void release(int frame) {
        int index = indexOf(frame);
        if (index < 0) {
            throw new IllegalArgumentException(
                    "frame 0x" + Integer.toHexString(frame)
                            + " is not a pool frame");
        }
        if (!allocated[index]) {
            throw new IllegalArgumentException("frame 0x"
                    + Integer.toHexString(frame) + " is not allocated");
        }
        allocated[index] = false;
        freeFrames.addLast(frame);
    }

    /**
     * @param frame the physical frame address
     * @return whether the frame belongs to this pool
     */
    public boolean isPoolFrame(int frame) {
        return indexOf(frame) >= 0;
    }

    /**
     * @return the number of pool frames
     */
    public int getCapacity() {
        return frameCount;
    }

    /**
     * @return the number of frames that are not allocated
     */
    public int getFreeCount() {
        return freeFrames.size();
    }

    /**
     * @return an unmodifiable snapshot of the free frames, in reuse
     *         order
     */
    public List<Integer> getFreeFrames() {
        return List.copyOf(freeFrames);
    }

    private int indexOf(int frame) {
        int offset = frame - firstFrame;
        if (offset < 0 || offset >= frameCount * 0x1000
                || (frame & 0xFFF) != 0) {
            return -1;
        }
        return offset / 0x1000;
    }
}