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
package pub.source.sysomat.kernel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The physical frame pool of task T3.3 (AGENTS.md section 3.3): the
 * frames the page-fault handler may load pages into. Pinned pages
 * (code and stack by default) live in fixed frames outside the pool
 * and are never managed here.
 *
 * <p>The pool normally hands out free frames in FIFO order and takes
 * them back in FIFO order, so a frame that was released first is reused
 * first. {@link #acquireLowest()} is the explicit Clock exception: it
 * fills free frames in ascending physical index order. The pool is pure
 * bookkeeping: it never touches memory or page tables; the {@link
 * PageFaultHandler} moves the data.</p>
 */
public class FramePool {

    private final int firstFrame;
    private final int frameCount;
    private final ArrayDeque<Integer> freeFrames = new ArrayDeque<>();
    private final boolean[] allocated;

    /**
     * Creates the pool over the frames starting at {@code firstFrame};
     * all frames begin free.
     *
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
     * Takes the physically lowest free frame. Clock uses this to fill
     * free frames in ascending pool-index order even after the loader's
     * staging rotated the ordinary FIFO free list.
     *
     * @return the lowest free frame address, or -1 when none is free
     */
    public int acquireLowest() {
        Integer lowest = null;
        for (Integer frame : freeFrames) {
            if (lowest == null || frame < lowest) {
                lowest = frame;
            }
        }
        if (lowest == null) {
            return -1;
        }
        freeFrames.removeFirstOccurrence(lowest);
        allocated[indexOf(lowest)] = true;
        return lowest;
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
     * Checks whether a frame belongs to this pool.
     *
     * @param frame the physical frame address
     * @return whether the frame belongs to this pool
     */
    public boolean isPoolFrame(int frame) {
        return indexOf(frame) >= 0;
    }

    /**
     * Maps a zero-based pool index to its physical frame address.
     *
     * @param index the zero-based pool frame index
     * @return the physical address of that frame
     * @throws IllegalArgumentException if the index is out of range
     */
    public int getFrameAddress(int index) {
        if (index < 0 || index >= frameCount) {
            throw new IllegalArgumentException("frame index out of range: " + index);
        }
        return firstFrame + index * 0x1000;
    }

    /**
     * Maps a physical frame address to its zero-based pool index.
     *
     * @param frame a physical frame address
     * @return its zero-based pool index, or -1 when it is outside the pool
     */
    public int getFrameIndex(int frame) {
        return indexOf(frame);
    }

    /**
     * Returns the total number of frames in the pool, free or
     * allocated.
     *
     * @return the number of pool frames
     */
    public int getCapacity() {
        return frameCount;
    }

    /**
     * Returns how many frames can still be handed out.
     *
     * @return the number of frames that are not allocated
     */
    public int getFreeCount() {
        return freeFrames.size();
    }

    /**
     * Lists the free frames in the order {@link #acquire()} hands them
     * out.
     *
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