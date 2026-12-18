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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import pub.source.sysomat.kernel.ReplacementStrategy;
import pub.source.sysomat.lang.Loader;

/**
 * Headless Swing wiring tests for {@link BeladyPanel}: bundle texts in
 * both languages, the Run button driving the model and the table, the
 * error label for invalid input, and a real paint run that proves the
 * curve component draws all three strategy polylines.
 */
class BeladyPanelTest {

    private static AppModel newApp(Locale locale) {
        return new AppModel(locale, Theme.LIGHT, new Loader(1024 * 1024));
    }

    @Test
    @DisplayName("German texts, default inputs and the default run fill the table")
    void germanTextsAndDefaultRun() {
        BeladyModel model = new BeladyModel();
        BeladyPanel panel = new BeladyPanel(newApp(Locale.GERMAN), model);
        Messages de = Messages.forLocale(Locale.GERMAN);

        JTextField field = SwingTestSupport.find(panel, JTextField.class).get(0);
        assertEquals(BeladyModel.DEFAULT_REFERENCE_TEXT, field.getText());
        JSpinner spinner = SwingTestSupport.find(panel, JSpinner.class).get(0);
        assertEquals(6, ((Number) spinner.getValue()).intValue());
        JButton run = findRunButton(panel, de.get("belady.run"));
        assertEquals(de.get("belady.run"), run.getText());
        List<JLabel> labels = SwingTestSupport.find(panel, JLabel.class);
        assertTrue(labels.stream().anyMatch(
                label -> de.get("belady.references").equals(label.getText())),
                "references caption comes from the bundle");
        assertTrue(labels.stream().anyMatch(
                label -> de.get("belady.maxFrames").equals(label.getText())),
                "max frames caption comes from the bundle");

        JTable table = SwingTestSupport.find(panel, JTable.class).get(0);
        assertEquals(de.get("belady.column.frames"), table.getColumnName(0));
        assertEquals(de.get("belady.column.fifo"), table.getColumnName(1));
        assertEquals(de.get("belady.column.lru"), table.getColumnName(2));
        assertEquals(de.get("belady.column.clock"), table.getColumnName(3));
        assertEquals(6, table.getRowCount(),
                "the constructor runs the default experiment");
        assertEquals(3, number(table, 2, 0).intValue());
        assertEquals(9L, number(table, 2, 1).longValue(),
                "FIFO at 3 frames");
        assertEquals(10L, number(table, 2, 2).longValue(),
                "LRU at 3 frames");
    }

    @Test
    @DisplayName("Run applies field and spinner and shows the Belady anomaly")
    void runButtonAppliesInputs() {
        BeladyModel model = new BeladyModel();
        BeladyPanel panel = new BeladyPanel(newApp(Locale.ENGLISH), model);
        Messages en = Messages.forLocale(Locale.ENGLISH);
        JTextField field = SwingTestSupport.find(panel, JTextField.class).get(0);
        JSpinner spinner = SwingTestSupport.find(panel, JSpinner.class).get(0);
        JButton run = findRunButton(panel, en.get("belady.run"));

        field.setText("1,2,3,4,1,2,5,1,2,3,4,5");
        spinner.setValue(4);
        run.doClick();

        assertEquals(4, model.getMaxFrameCount());
        assertEquals(4, model.getResult().getMaxFrameCount());
        JTable table = SwingTestSupport.find(panel, JTable.class).get(0);
        assertEquals(4, table.getRowCount());
        assertEquals(9L, number(table, 2, 1).longValue(),
                "FIFO at 3 frames");
        assertEquals(10L, number(table, 3, 1).longValue(),
                "FIFO at 4 frames: the Belady anomaly");
        assertEquals(10L, number(table, 2, 2).longValue(),
                "LRU at 3 frames");
        assertEquals(8L, number(table, 3, 2).longValue(),
                "LRU at 4 frames");
        assertEquals(model.getResult().getPageFaults(ReplacementStrategy.CLOCK, 3),
                number(table, 2, 3).longValue(), "Clock column is filled");
    }

    @Test
    @DisplayName("invalid input shows the bundle error and keeps the old result")
    void invalidInputShowsError() {
        BeladyModel model = new BeladyModel();
        BeladyPanel panel = new BeladyPanel(newApp(Locale.ENGLISH), model);
        Messages en = Messages.forLocale(Locale.ENGLISH);
        JTextField field = SwingTestSupport.find(panel, JTextField.class).get(0);
        JButton run = findRunButton(panel, en.get("belady.run"));
        JTable table = SwingTestSupport.find(panel, JTable.class).get(0);

        field.setText("1,2,x");
        run.doClick();

        JLabel error = findVisibleLabel(panel, en.get("belady.invalid"));
        assertNotNull(error, "the invalid text comes from the bundle");
        assertEquals(BeladyModel.DEFAULT_REFERENCE_TEXT,
                model.getReferenceText(),
                "invalid input must not reach the model");
        assertEquals(6, table.getRowCount(),
                "the previous result stays visible");

        field.setText("1,2,3");
        run.doClick();
        assertNull(findVisibleLabel(panel, en.get("belady.invalid")),
                "a successful run hides the error again");
        assertEquals("1,2,3", model.getReferenceText());
    }

    @Test
    @DisplayName("applyTexts switches all visible texts to English")
    void localeSwitch() {
        AppModel app = newApp(Locale.GERMAN);
        BeladyPanel panel = new BeladyPanel(app, new BeladyModel());
        app.setLocale(Locale.ENGLISH);
        panel.applyTexts();
        Messages en = Messages.forLocale(Locale.ENGLISH);

        JButton run = findRunButton(panel, en.get("belady.run"));
        assertEquals(en.get("belady.run"), run.getText());
        JTable table = SwingTestSupport.find(panel, JTable.class).get(0);
        assertEquals(en.get("belady.column.frames"), table.getColumnName(0));
        assertEquals(en.get("belady.column.fifo"), table.getColumnName(1));
        assertEquals(en.get("belady.column.lru"), table.getColumnName(2));
        assertEquals(en.get("belady.column.clock"), table.getColumnName(3));
    }

    @Test
    @DisplayName("the curve component paints all three strategy polylines")
    void curvePaintsThreeStrategies() {
        BeladyModel model = new BeladyModel();
        BeladyPanel panel = new BeladyPanel(newApp(Locale.ENGLISH), model);
        BeladyPanel.CurveComponent curve = SwingTestSupport
                .find(panel, BeladyPanel.CurveComponent.class).get(0);

        int width = 480;
        int height = 320;
        curve.setSize(width, height);
        BufferedImage image = new BufferedImage(
                width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            curve.paint(g);
        } finally {
            g.dispose();
        }

        assertTrue(countPixels(image, BeladyPanel.CurveComponent.FIFO_COLOR) > 0,
                "the FIFO polyline is painted");
        assertTrue(countPixels(image, BeladyPanel.CurveComponent.LRU_COLOR) > 0,
                "the LRU polyline is painted");
        assertTrue(countPixels(image, BeladyPanel.CurveComponent.CLOCK_COLOR) > 0,
                "the Clock polyline is painted");
    }

    private static Number number(JTable table, int row, int column) {
        return (Number) table.getValueAt(row, column);
    }

    /**
     * Finds the Run button by its bundle text; the spinner's LAF arrow
     * buttons are {@link JButton}s as well and carry no text.
     */
    private static JButton findRunButton(BeladyPanel panel, String text) {
        return SwingTestSupport.find(panel, JButton.class).stream()
                .filter(button -> text.equals(button.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "run button with text " + text + " not found"));
    }

    private static JLabel findVisibleLabel(BeladyPanel panel, String text) {
        return SwingTestSupport.find(panel, JLabel.class).stream()
                .filter(label -> text.equals(label.getText()))
                .filter(JLabel::isVisible)
                .findFirst()
                .orElse(null);
    }

    private static int countPixels(BufferedImage image, Color color) {
        int rgb = color.getRGB();
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) == rgb) {
                    count++;
                }
            }
        }
        return count;
    }
}
