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
 * Chooses the page a full frame pool evicts next (AGENTS.md section
 * 3.3, task T6.6). The {@link PageFaultHandler} offers its eviction
 * candidates — the loaded, non-pinned pages in load order — and takes
 * back the index of the one to evict. Without a selector the handler
 * evicts its own oldest candidate (FIFO); a {@link GuestVictimSelector}
 * lets a SysC {@code page_victim} function decide instead.
 *
 * <p>The arrays hold one entry per candidate, indexed 0 to n-1: the
 * candidate's virtual page, the logical time it was loaded, the
 * logical time it was last observed accessed, and its A bit (0 or 1,
 * read but never cleared — clearing an A bit requires a TLB flush,
 * AGENTS.md section 4.4). {@code loaded_at} and {@code last_access}
 * are simulator knowledge; real hardware provides neither (see {@code
 * docs/upcalls.md}).</p>
 */
public interface VictimSelector {

    /**
     * Picks the eviction candidate.
     *
     * @param n          the number of candidates, at least 1
     * @param page       the candidates' virtual page numbers
     * @param loadedAt   when each candidate was loaded (logical time)
     * @param lastAccess when each candidate was last observed accessed
     *                   (logical time)
     * @param accessed   each candidate's A bit, 0 or 1
     * @return the index of the candidate to evict, 0 to n-1
     * @throws VictimSelectorException when the selection failed; the
     *         handler then falls back to its own FIFO order and reports
     *         the reason
     */
    int select(int n, int[] page, int[] loadedAt, int[] lastAccess,
            int[] accessed) throws VictimSelectorException;
}