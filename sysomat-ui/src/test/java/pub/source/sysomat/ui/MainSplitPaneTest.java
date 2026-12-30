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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/** Checks the initial log height and user-controlled resizing headlessly. */
class MainSplitPaneTest {

    @Test
    void emptyLogStartsCompactAndCanBeResized() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel log = new JPanel();
            log.setMinimumSize(new Dimension(0, 30));
            MainWindow.MainSplitPane split = new MainWindow.MainSplitPane(
                    new JPanel(), log);
            split.setSize(800, 600);
            split.doLayout();
            assertEquals(60, log.getHeight());

            split.setDividerLocation(400);
            split.doLayout();
            int expandedHeight = log.getHeight();
            assertTrue(expandedHeight > 160);

            split.doLayout();
            assertEquals(expandedHeight, log.getHeight());
        });
    }

    @Test
    void initialLogRespectsMinimumHeight() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel log = new JPanel();
            log.setMinimumSize(new Dimension(0, 90));
            MainWindow.MainSplitPane split = new MainWindow.MainSplitPane(
                    new JPanel(), log);
            split.setSize(800, 600);
            split.doLayout();
            assertEquals(90, log.getHeight());
        });
    }
}
