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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import pub.source.sysomat.kernel.Process;
import pub.source.sysomat.kernel.ProcessState;
import pub.source.sysomat.lang.Loader;
import pub.source.sysomat.machine.EventLog;
import pub.source.sysomat.machine.cpu.CpuState;
import pub.source.sysomat.machine.mmu.Mmu;

/** Machine-integration tests for the actions wired into the main window. */
class MemoryLabActionsTest {

    @Test
    @DisplayName("the wired edit, flush and step actions produce the accepted #PF")
    void wiredActionsProducePageFault() {
        String source = "section .text\n"
                + "start:\n"
                + "    mov eax, [total]\n"
                + "    mov eax, [total]\n"
                + "spin:\n"
                + "    jmp spin\n"
                + "section .data\n"
                + "total:\n"
                + "    dd 42\n";
        Loader loader = TestMachines.loader(source);
        Process process = loader.getKernel().getRunning();
        loader.getCpu().step();
        MemoryLabModel model = new MemoryLabModel(loader);
        MemoryLabModel.EntryRow data = null;
        for (MemoryLabModel.EntryRow entry : model.getSnapshot().getEntries()) {
            if (entry.isLeaf()
                    && entry.getVirtualAddress() == TestMachines.TOTAL_VA) {
                data = entry;
                break;
            }
        }
        assertNotNull(data);

        try (MachineController controller = new MachineController(loader)) {
            MemoryLabActions actions = new MemoryLabActions(controller);
            long flushes = loader.getMmu().getTlb().getFlushCount();
            actions.setEntryBit(data.getPhysicalAddress(),
                    Mmu.ENTRY_PRESENT, false);
            actions.flushTlb();
            controller.step();
            controller.awaitIdle();

            assertEquals(flushes + 1, loader.getMmu().getTlb().getFlushCount());
            assertEquals(ProcessState.TERMINATED, process.getState());
            assertEquals(14, process.getFaultVector());
            assertEquals(4, process.getExitCode());
            assertEquals(CpuState.STOPPED, loader.getCpu().getState());
            assertTrue(controller.getEventModel().getVisibleRecords().stream()
                    .anyMatch(record -> record.getKind()
                            == EventLog.Entry.Kind.EXTERNAL
                            && record.getText().contains("page-table")));
            assertTrue(controller.getEventModel().getVisibleRecords().stream()
                    .anyMatch(record -> record.getKind()
                            == EventLog.Entry.Kind.EXTERNAL
                            && record.getText().contains("TLB flush")));
        }
    }
}
