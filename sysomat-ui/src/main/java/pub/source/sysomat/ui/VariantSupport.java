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

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.util.IdentityHashMap;
import java.util.Map;

import javax.swing.text.JTextComponent;

/**
 * Applies the retro and CRT palettes to a Swing component tree and
 * remembers the original normal appearance for a lossless return to
 * {@link UiVariant#NORMAL}. No look-and-feel change is needed for the
 * variants, so existing Light/Dark behaviour remains independent.
 */
final class VariantSupport {

    private static final Color RETRO_BACKGROUND = new Color(0x10, 0x18, 0x20);
    private static final Color RETRO_FOREGROUND = new Color(0xE0, 0xD0, 0x80);
    private static final Color CRT_BACKGROUND = new Color(0x02, 0x08, 0x04);
    private static final Color CRT_FOREGROUND = new Color(0x40, 0xFF, 0x80);
    private static final Font RETRO_FONT =
            new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    private static final Font CRT_FONT =
            new Font(Font.MONOSPACED, Font.PLAIN, 14);

    private final Map<Component, State> originals = new IdentityHashMap<>();

    /**
     * Applies a non-normal variant to a component and all its children.
     * Original values are captured only once, so switching between RETRO
     * and CRT never loses the normal starting point.
     *
     * @param root component tree to style, may be {@code null}
     * @param variant requested variant
     */
    void apply(Component root, UiVariant variant) {
        if (root == null) {
            return;
        }
        if (variant == null || variant == UiVariant.NORMAL) {
            restore();
            return;
        }
        styleTree(root, variant);
    }

    /** Restores every captured normal font and colour. */
    void restore() {
        for (Map.Entry<Component, State> entry : originals.entrySet()) {
            entry.getValue().restore(entry.getKey());
        }
        originals.clear();
    }

    private void styleTree(Component component, UiVariant variant) {
        originals.computeIfAbsent(component, State::new);
        boolean crt = variant == UiVariant.CRT;
        Color background = crt ? CRT_BACKGROUND : RETRO_BACKGROUND;
        Color foreground = crt ? CRT_FOREGROUND : RETRO_FOREGROUND;
        component.setBackground(background);
        component.setForeground(foreground);
        component.setFont(crt ? CRT_FONT : RETRO_FONT);
        if (component instanceof JTextComponent text) {
            text.setCaretColor(foreground);
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                styleTree(child, variant);
            }
        }
    }

    /** Original values of one component. */
    private static final class State {
        private final Font font;
        private final Color background;
        private final Color foreground;
        private final Color caretColor;

        State(Component component) {
            font = component.getFont();
            background = component.getBackground();
            foreground = component.getForeground();
            caretColor = component instanceof JTextComponent text
                    ? text.getCaretColor() : null;
        }

        void restore(Component component) {
            component.setFont(font);
            component.setBackground(background);
            component.setForeground(foreground);
            if (component instanceof JTextComponent text) {
                text.setCaretColor(caretColor);
            }
        }
    }
}
