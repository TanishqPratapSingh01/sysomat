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
package de.hawhhamburg.sysomat.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;

import javax.swing.JTabbedPane;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link MachineViews}. The panel is a {@code JPanel}, so it
 * builds and refreshes without a display; these tests guard the Swing
 * wiring — the four tabs, the bundle-driven titles and the
 * refresh/rebind lifecycle — on any machine, with or without a screen.
 * The full window needs a display and is covered by the manual smoke
 * test instead.
 */
class MachineViewsTest {

    private static MachineViews germanViews() {
        AppModel model = new AppModel(Locale.GERMAN, Theme.LIGHT,
                TestMachines.sampleLoader());
        return new MachineViews(model);
    }

    private static JTabbedPane tabsOf(MachineViews views) {
        assertTrue(views.getComponent(0) instanceof JTabbedPane,
                "the panel holds a tabbed pane");
        return (JTabbedPane) views.getComponent(0);
    }

    @Test
    @DisplayName("the views build four tabs")
    void buildsFourTabs() {
        assertEquals(4, tabsOf(germanViews()).getTabCount());
    }

    @Test
    @DisplayName("the tab titles come from the message bundle")
    void tabTitlesFromBundle() {
        MachineViews views = germanViews();
        views.applyTexts();
        JTabbedPane tabs = tabsOf(views);
        assertAll(
                () -> assertEquals("Register", tabs.getTitleAt(0)),
                () -> assertEquals("Hexdump", tabs.getTitleAt(1)),
                () -> assertEquals("Disassembly", tabs.getTitleAt(2)),
                () -> assertEquals("Stack", tabs.getTitleAt(3)));
    }

    @Test
    @DisplayName("retexting, refreshing and rebinding need no display")
    void lifecycleWithoutDisplay() {
        MachineViews views = germanViews();
        assertAll(
                () -> assertDoesNotThrow(views::applyTexts),
                () -> assertDoesNotThrow(views::refresh),
                () -> assertDoesNotThrow(
                        () -> views.setLoader(TestMachines.sampleLoader())),
                () -> assertDoesNotThrow(views::refresh));
    }
}