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

import java.util.Locale;

/**
 * The memory laboratory's mutations (task T8.1), confined to the
 * machine controller's executor and write lock. Keeping this wiring in
 * a separate class lets the machine-integration tests exercise the
 * same actions as the Swing checkboxes and flush button.
 */
final class MemoryLabActions implements MemoryLabPanel.ActionHandler {

    private final MachineController controller;

    /**
     * @param controller the execution controller, not {@code null}
     */
    MemoryLabActions(MachineController controller) {
        if (controller == null) {
            throw new IllegalArgumentException("controller must not be null");
        }
        this.controller = controller;
    }

    @Override
    public void setEntryBit(int physicalAddress, int mask, boolean set) {
        String description = String.format(Locale.ROOT,
                "page-table %08X mask %02X=%d",
                physicalAddress, mask, set ? 1 : 0);
        controller.mutate(description, loader ->
                MemoryLabModel.writeEntryBit(loader, physicalAddress,
                        mask, set));
    }

    @Override
    public void flushTlb() {
        controller.mutate("TLB flush", loader ->
                loader.getMmu().getTlb().flush());
    }
}
