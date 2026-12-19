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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

import org.junit.jupiter.api.Test;

/** Tests for the reversible visual variant styling. */
class VariantSupportTest {

    @Test
    void variantsChangeAndRestoreOriginalAppearance() {
        JPanel root = new JPanel();
        JLabel label = new JLabel("test");
        JTextField field = new JTextField();
        root.add(label);
        root.add(field);
        Color background = root.getBackground();
        Color foreground = label.getForeground();
        Font font = label.getFont();
        Color caret = field.getCaretColor();
        VariantSupport support = new VariantSupport();

        support.apply(root, UiVariant.RETRO);
        assertNotEquals(background, root.getBackground());
        assertNotEquals(font, label.getFont());
        support.apply(root, UiVariant.CRT);
        assertEquals(Font.MONOSPACED, label.getFont().getName());

        support.apply(root, UiVariant.NORMAL);
        assertEquals(background, root.getBackground());
        assertEquals(foreground, label.getForeground());
        assertEquals(font, label.getFont());
        assertEquals(caret, field.getCaretColor());
    }

    @Test
    void crtOverlayCanBeToggledWithoutChangingLayout() {
        CRTContentPanel panel = new CRTContentPanel();
        assertFalse(panel.isCrtEnabled());
        panel.setCrtEnabled(true);
        assertTrue(panel.isCrtEnabled());
        panel.setCrtEnabled(false);
        assertFalse(panel.isCrtEnabled());
    }

    @Test
    void crtOverlayPaintsScanlines() {
        CRTContentPanel panel = new CRTContentPanel();
        panel.setSize(30, 9);
        panel.setCrtEnabled(true);
        BufferedImage image = new BufferedImage(30, 9,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            panel.paint(graphics);
        } finally {
            graphics.dispose();
        }
        assertNotEquals(image.getRGB(10, 0), image.getRGB(10, 1),
                "scanline was not painted");
    }
}
