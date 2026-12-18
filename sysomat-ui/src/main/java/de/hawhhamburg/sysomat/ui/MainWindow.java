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

import java.awt.BorderLayout;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * The main window of task T7.1: a menu bar (File, View, Help), a
 * status bar and an empty centre that later tasks fill with the
 * machine views (T7.2 onwards). Every visible string comes from
 * {@link Messages} (AGENTS.md section 2.2); switching the language in
 * the View menu re-reads all texts at runtime, so no restart is
 * needed — the acceptance criterion of T7.1.
 *
 * <p>The window is a thin Swing layer over the headless view model
 * {@link AppModel}: menu actions only mutate the model, and a single
 * property-change listener refreshes the texts (language) or the
 * look-and-feel (theme). All logic lives in the model and is
 * unit-tested.</p>
 */
public class MainWindow extends JFrame {

    private static final long serialVersionUID = 1L;

    private final AppModel model;

    private JMenu fileMenu;
    private JMenu viewMenu;
    private JMenu helpMenu;
    private JMenu languageMenu;
    private JMenu themeMenu;
    private JMenuItem newItem;
    private JMenuItem openItem;
    private JMenuItem saveItem;
    private JMenuItem exitItem;
    private JRadioButtonMenuItem germanItem;
    private JRadioButtonMenuItem englishItem;
    private JRadioButtonMenuItem lightItem;
    private JRadioButtonMenuItem darkItem;
    private JMenuItem aboutItem;
    private JLabel statusLabel;
    private MachineViews machineViews;

    private final ButtonGroup languageGroup = new ButtonGroup();
    private final ButtonGroup themeGroup = new ButtonGroup();

    /**
     * @param model the view model this window displays and controls
     */
    public MainWindow(AppModel model) {
        this.model = model;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        buildMenu();
        buildContent();
        applyTexts();
        model.addPropertyChangeListener(event -> {
            switch (event.getPropertyName()) {
                case AppModel.PROP_LOCALE -> applyTexts();
                case AppModel.PROP_THEME -> {
                    Themes.apply(model.getTheme());
                    SwingUtilities.updateComponentTreeUI(this);
                }
                default -> {
                    // PROP_SESSION: point the machine views at the new
                    // machine (task T7.2)
                    machineViews.setLoader(model.getLoader());
                }
            }
        });
    }

    private void buildMenu() {
        JMenuBar menuBar = new JMenuBar();

        fileMenu = new JMenu();
        newItem = accelItem(KeyEvent.VK_N);
        openItem = accelItem(KeyEvent.VK_O);
        saveItem = accelItem(KeyEvent.VK_S);
        exitItem = accelItem(KeyEvent.VK_Q);
        fileMenu.add(newItem);
        fileMenu.add(openItem);
        fileMenu.add(saveItem);
        fileMenu.addSeparator();
        fileMenu.add(exitItem);

        viewMenu = new JMenu();
        languageMenu = new JMenu();
        germanItem = new JRadioButtonMenuItem();
        englishItem = new JRadioButtonMenuItem();
        languageGroup.add(germanItem);
        languageGroup.add(englishItem);
        languageMenu.add(germanItem);
        languageMenu.add(englishItem);
        themeMenu = new JMenu();
        lightItem = new JRadioButtonMenuItem();
        darkItem = new JRadioButtonMenuItem();
        themeGroup.add(lightItem);
        themeGroup.add(darkItem);
        themeMenu.add(lightItem);
        themeMenu.add(darkItem);
        viewMenu.add(languageMenu);
        viewMenu.add(themeMenu);

        helpMenu = new JMenu();
        aboutItem = new JMenuItem();
        helpMenu.add(aboutItem);

        menuBar.add(fileMenu);
        menuBar.add(viewMenu);
        menuBar.add(helpMenu);
        setJMenuBar(menuBar);

        // actions only mutate the model; the listener above refreshes
        newItem.addActionListener(e -> {
            model.newSession();
            setStatus(model.getMessages().get("status.new"));
        });
        openItem.addActionListener(e -> openSession());
        saveItem.addActionListener(e -> saveSession());
        exitItem.addActionListener(e -> dispose());
        germanItem.addActionListener(e -> model.setLocale(Locale.GERMAN));
        englishItem.addActionListener(e -> model.setLocale(Locale.ENGLISH));
        lightItem.addActionListener(e -> model.setTheme(Theme.LIGHT));
        darkItem.addActionListener(e -> model.setTheme(Theme.DARK));
        aboutItem.addActionListener(e -> showAbout());
    }

    private JMenuItem accelItem(int keyCode) {
        JMenuItem item = new JMenuItem();
        item.setAccelerator(KeyStroke.getKeyStroke(
                keyCode, InputEvent.CTRL_DOWN_MASK));
        return item;
    }

    private void buildContent() {
        statusLabel = new JLabel();
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(statusLabel, BorderLayout.SOUTH);
        machineViews = new MachineViews(model);
        add(machineViews, BorderLayout.CENTER);
    }

    /** Re-reads every visible string from the current messages. */
    private void applyTexts() {
        Messages messages = model.getMessages();
        setTitle(messages.get("app.title"));
        fileMenu.setText(messages.get("menu.file"));
        viewMenu.setText(messages.get("menu.view"));
        helpMenu.setText(messages.get("menu.help"));
        languageMenu.setText(messages.get("view.language"));
        themeMenu.setText(messages.get("view.theme"));
        newItem.setText(messages.get("file.new"));
        newItem.setToolTipText(messages.get("file.new.tip"));
        openItem.setText(messages.get("file.open"));
        saveItem.setText(messages.get("file.save"));
        exitItem.setText(messages.get("file.exit"));
        germanItem.setText(messages.get("view.language.de"));
        englishItem.setText(messages.get("view.language.en"));
        lightItem.setText(messages.get("view.theme.light"));
        darkItem.setText(messages.get("view.theme.dark"));
        aboutItem.setText(messages.get("help.about"));
        boolean german = Locale.GERMAN.equals(model.getLocale());
        germanItem.setSelected(german);
        englishItem.setSelected(!german);
        lightItem.setSelected(model.getTheme() == Theme.LIGHT);
        darkItem.setSelected(model.getTheme() == Theme.DARK);
        machineViews.applyTexts();
        setStatus(messages.get("status.ready"));
    }

    private void openSession() {
        JFileChooser chooser = createChooser();
        chooser.setDialogTitle(model.getMessages().get("dialog.open.title"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            try {
                model.loadSession(SessionStore.read(file));
                setStatus(model.getMessages().get("status.loaded",
                        file.getName()));
            } catch (IOException | RuntimeException e) {
                setStatus(model.getMessages().get("status.failed",
                        file.getName()));
                showError(model.getMessages().get("dialog.open.title"), e);
            }
        }
    }

    private void saveSession() {
        JFileChooser chooser = createChooser();
        chooser.setDialogTitle(model.getMessages().get("dialog.save.title"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            if (!file.getName().toLowerCase(Locale.ROOT)
                    .endsWith(".sysomat")) {
                file = new File(file.getParentFile(),
                        file.getName() + ".sysomat");
            }
            try {
                SessionStore.write(file, model.saveSession());
                setStatus(model.getMessages().get("status.saved",
                        file.getName()));
            } catch (IOException | RuntimeException e) {
                setStatus(model.getMessages().get("status.failed",
                        file.getName()));
                showError(model.getMessages().get("dialog.save.title"), e);
            }
        }
    }

    private JFileChooser createChooser() {
        JFileChooser chooser = new JFileChooser();
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter(
                model.getMessages().get("dialog.session.filter"),
                "sysomat"));
        return chooser;
    }

    private void showAbout() {
        JOptionPane.showMessageDialog(this,
                model.getMessages().get("help.about.text"),
                model.getMessages().get("help.about.title"),
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void showError(String title, Exception error) {
        JOptionPane.showMessageDialog(this, String.valueOf(error.getMessage()),
                title, JOptionPane.ERROR_MESSAGE);
    }

    private void setStatus(String text) {
        statusLabel.setText(text);
    }
}