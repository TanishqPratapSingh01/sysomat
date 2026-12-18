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

/**
 * Application entry point (task T7.1). Builds the view model, installs
 * the initial theme and shows the main window on the event dispatch
 * thread. The look-and-feel is installed before the first window is
 * created, as Swing requires.
 */
public final class Main {

    private Main() {
    }

    /**
     * Starts the application.
     *
     * @param args ignored
     */
    public static void main(String[] args) {
        AppModel model = new AppModel();
        SwingUtilities.invokeLater(() -> {
            Themes.apply(model.getTheme());
            MainWindow window = new MainWindow(model);
            window.setSize(900, 600);
            window.setLocationRelativeTo(null);
            window.setVisible(true);
        });
    }
}