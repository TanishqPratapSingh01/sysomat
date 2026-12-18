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

/**
 * The page replacement strategies a full frame pool can apply (task
 * T8.2, AGENTS.md section 3.3): which loaded page is evicted next when
 * no free frame is left. The headless {@code PageReplacementSimulator}
 * in the {@code stats} package computes the page fault counts of these
 * strategies for a given reference string, which feeds the page fault
 * statistics and the Belady experiment (faults over frame count).
 */
public enum ReplacementStrategy {

    /**
     * First in, first out: evicts the page that has been loaded longest.
     * A hit does not change the eviction order.
     */
    FIFO,

    /**
     * Least recently used: evicts the page whose last access lies oldest
     * in logical time. Every hit refreshes the recency of the page.
     */
    LRU,

    /**
     * Clock (second chance): the frames form a circular buffer scanned by
     * a hand that starts at frame index 0. Free frames are filled in
     * ascending index order and a newly loaded page starts with its
     * accessed bit (A) set; a hit sets the A bit of the hit frame. When a
     * frame is needed, the hand clears a set A bit and advances; it
     * replaces the page in a frame whose A bit is clear and then advances
     * to the next frame.
     */
    CLOCK
}
