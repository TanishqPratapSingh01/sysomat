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

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Installs the light and dark colour themes (task T7.1) on top of
 * FlatLaf, the look-and-feel library AGENTS.md section 2.6 allows for
 * the UI module. This is the only place that touches the
 * look-and-feel, so the view model stays headless.
 *
 * <p>The application never crashes when a theme cannot be installed
 * (AGENTS.md section 3.3: the Java application must never crash); it
 * then keeps the current look-and-feel.</p>
 */
final class Themes {

    private Themes() {
    }

    /**
     * Installs the look-and-feel of one theme. Call this before the
     * first window is shown; for a runtime switch call
     * {@link #apply(Theme)} and afterwards
     * {@link SwingUtilities#updateComponentTreeUI} on the visible
     * window so the new colours take effect.
     *
     * @param theme the theme to install, {@code null} selects
     *        {@link Theme#LIGHT}
     */
    static void apply(Theme theme) {
        try {
            UIManager.setLookAndFeel(theme == Theme.DARK
                    ? new com.formdev.flatlaf.FlatDarkLaf()
                    : new com.formdev.flatlaf.FlatLightLaf());
        } catch (Exception | LinkageError e) {
            System.err.println("theme not applied, keeping the current "
                    + "look and feel: " + e);
        }
    }
}