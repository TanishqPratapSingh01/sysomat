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

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;

import javax.swing.JPanel;

/**
 * Content container that can paint a non-interactive CRT overlay after
 * its children. The overlay does not participate in layout or event
 * dispatch, so every control remains usable in CRT mode.
 */
final class CRTContentPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final Color PHOSPHOR_TINT = new Color(20, 255, 120, 10);
    private static final Color SCANLINE = new Color(0, 0, 0, 55);

    private boolean crtEnabled;

    CRTContentPanel() {
        super(new BorderLayout());
    }

    /**
     * Enables or disables the scanline and phosphor overlay.
     *
     * @param enabled whether CRT optics should be painted
     */
    void setCrtEnabled(boolean enabled) {
        if (crtEnabled != enabled) {
            crtEnabled = enabled;
            repaint();
        }
    }

    /**
     * Returns whether the CRT overlay is currently enabled.
     *
     * @return whether the CRT overlay is currently enabled
     */
    boolean isCrtEnabled() {
        return crtEnabled;
    }

    @Override
    protected void paintChildren(Graphics graphics) {
        super.paintChildren(graphics);
        if (!crtEnabled) {
            return;
        }
        Graphics2D overlay = (Graphics2D) graphics.create();
        try {
            int width = getWidth();
            int height = getHeight();
            overlay.setColor(PHOSPHOR_TINT);
            overlay.fillRect(0, 0, width, height);
            overlay.setColor(SCANLINE);
            for (int y = 1; y < height; y += 3) {
                overlay.fillRect(0, y, width, 1);
            }
        } finally {
            overlay.dispose();
        }
    }
}
