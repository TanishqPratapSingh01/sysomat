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
package pub.source.sysomat.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import pub.source.sysomat.kernel.BootInfo;
import pub.source.sysomat.kernel.PageFaultHandler;
import pub.source.sysomat.machine.mmu.Mmu;

/** Real-machine tests for the T8.3 statistics listener. */
class PageFaultStatisticsTest {

    @Test
    void listenerSeesRealAccessAndFaultEventsInLogicalTime() throws Exception {
        Loader loader = new Loader(2 * 1024 * 1024, 1024,
                BootInfo.DEFAULT_MAX_PROCESSES, 2 * Mmu.PAGE_SIZE);
        loader.load(new Assembler().assemble(String.join("\n",
                "section .text",
                "start:",
                "    mov eax, [value]",
                "    mov ebx, 0",
                "    mov eax, 1",
                "    int 0x80",
                "section .data",
                "value:",
                "    dd 7")));
        int cr3 = loader.getKernel().getRunning().getContext().getCr3();
        List<String> events = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        loader.getPageFaultHandler().addStatisticsListener(
                new PageFaultHandler.StatisticsListener() {
                    @Override
                    public void onPageAccess(int eventCr3, int virtualPage,
                            long logicalTime) {
                        events.add("access:" + eventCr3 + ":" + virtualPage);
                        times.add(logicalTime);
                    }

                    @Override
                    public void onPageFault(int eventCr3, int virtualPage,
                            long logicalTime) {
                        events.add("fault:" + eventCr3 + ":" + virtualPage);
                        times.add(logicalTime);
                    }
                });

        loader.getCpu().run(100);

        assertTrue(events.contains("fault:" + cr3 + ":" + 0x401),
                "the real data fault reaches the listener");
        assertTrue(events.stream().filter(event ->
                event.equals("access:" + cr3 + ":" + 0x401)).count() >= 2,
                "the faulting access and its retry are both visible");
        assertEquals(1, events.stream()
                .filter(event -> event.startsWith("fault:")).count());
        for (int i = 1; i < times.size(); i++) {
            assertTrue(times.get(i) >= times.get(i - 1),
                    "logical timestamps never go backwards");
        }
    }
}
