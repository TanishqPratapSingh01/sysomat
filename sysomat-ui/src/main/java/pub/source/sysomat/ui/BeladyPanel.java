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

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.UIManager;
import javax.swing.table.AbstractTableModel;

import pub.source.sysomat.kernel.ReplacementStrategy;
import pub.source.sysomat.stats.PageReplacementSimulator.CurvePoint;

/**
 * Thin Swing view of {@link BeladyModel} (task T8.2): a reference text
 * field, a maximum-frame spinner and a Run button on top, a table of
 * the page fault counts per frame count and strategy plus a custom
 * component that paints the three Belady curves as labelled polylines.
 * All logic lives in the headless {@link BeladyModel}; this panel only
 * wiring and painting. Every visible natural-language text comes from
 * the {@code i18n/messages} bundle via {@link #applyTexts()}; the
 * technical strategy names FIFO/LRU/Clock may stay as they are.
 */
final class BeladyPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final AppModel app;
    private final BeladyModel model;

    private final JLabel referencesCaption = new JLabel();
    private final JTextField referenceField = new JTextField(32);
    private final JLabel maxFramesCaption = new JLabel();
    private final JSpinner maxFramesSpinner =
            new JSpinner(new SpinnerNumberModel(1, 1, 1024, 1));
    private final JButton runButton = new JButton();
    private final JLabel errorLabel = new JLabel();
    private final CurveTableModel tableModel = new CurveTableModel();
    private final JTable table = new JTable(tableModel);
    private final CurveComponent curve = new CurveComponent();

    /**
     * @param app   the application model (locale, messages), not
     *        {@code null}
     * @param model the Belady view model, not {@code null}
     * @throws IllegalArgumentException if an argument is {@code null}
     */
    BeladyPanel(AppModel app, BeladyModel model) {
        if (app == null || model == null) {
            throw new IllegalArgumentException("app and model must not be null");
        }
        this.app = app;
        this.model = model;
        setLayout(new BorderLayout(4, 4));
        buildContent();
        applyTexts();
        referenceField.setText(model.getReferenceText());
        maxFramesSpinner.setValue(model.getMaxFrameCount());
        if (model.getResult() == null) {
            model.run();
        }
        refresh();
    }

    private void buildContent() {
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        controls.add(referencesCaption);
        controls.add(referenceField);
        controls.add(maxFramesCaption);
        controls.add(maxFramesSpinner);
        controls.add(runButton);

        errorLabel.setForeground(new Color(0xB0, 0x00, 0x00));
        errorLabel.setVisible(false);

        JPanel north = new JPanel(new BorderLayout());
        north.add(controls, BorderLayout.NORTH);
        north.add(errorLabel, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(table), curve);
        split.setResizeWeight(0.35);
        add(split, BorderLayout.CENTER);

        runButton.addActionListener(event -> onRun());
    }

    /** Reads the inputs into the model, runs it and repaints. */
    private void onRun() {
        try {
            model.setReferenceText(referenceField.getText());
            model.setMaxFrameCount(
                    ((Number) maxFramesSpinner.getValue()).intValue());
            model.run();
            errorLabel.setVisible(false);
        } catch (IllegalArgumentException invalid) {
            errorLabel.setText(app.getMessages().get("belady.invalid"));
            errorLabel.setVisible(true);
        }
        refresh();
    }

    /** Re-reads the model result into the table and the curve. */
    void refresh() {
        tableModel.setResult(model.getResult());
        curve.setData(model.getResult(), app.getMessages());
    }

    /** Re-applies all bundle texts, e.g. after a language change. */
    void applyTexts() {
        Messages messages = app.getMessages();
        referencesCaption.setText(messages.get("belady.references"));
        maxFramesCaption.setText(messages.get("belady.maxFrames"));
        runButton.setText(messages.get("belady.run"));
        tableModel.setHeaders(messages);
        curve.setTexts(messages);
        if (errorLabel.isVisible()) {
            errorLabel.setText(messages.get("belady.invalid"));
        }
    }

    /** The table of page fault counts: one row per frame count. */
    private static final class CurveTableModel extends AbstractTableModel {

        private static final long serialVersionUID = 1L;

        private final ReplacementStrategy[] strategies =
                ReplacementStrategy.values();
        private String[] headers = {"", "", "", ""};
        private BeladyModel.Result result;

        void setHeaders(Messages messages) {
            headers = new String[] {
                    messages.get("belady.column.frames"),
                    messages.get("belady.column.fifo"),
                    messages.get("belady.column.lru"),
                    messages.get("belady.column.clock")};
            fireTableStructureChanged();
        }

        void setResult(BeladyModel.Result newResult) {
            result = newResult;
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return result == null ? 0 : result.getMaxFrameCount();
        }

        @Override
        public int getColumnCount() {
            return 1 + strategies.length;
        }

        @Override
        public String getColumnName(int column) {
            return headers[column];
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return column == 0 ? Integer.class : Long.class;
        }

        @Override
        public Object getValueAt(int row, int column) {
            int frameCount = row + 1;
            if (column == 0) {
                return frameCount;
            }
            return result.getPageFaults(strategies[column - 1], frameCount);
        }
    }

    /**
     * Paints the three Belady curves (page faults over frame count) as
     * labelled polylines with axes and a legend, without any external
     * chart dependency. FIFO, LRU and Clock each get their own colour;
     * the legend and the axis titles come from the message bundle.
     */
    static final class CurveComponent extends JComponent {

        private static final long serialVersionUID = 1L;

        /** The colour of the FIFO polyline. */
        static final Color FIFO_COLOR = new Color(0xC0, 0x39, 0x2B);
        /** The colour of the LRU polyline. */
        static final Color LRU_COLOR = new Color(0x1F, 0x4E, 0xC4);
        /** The colour of the Clock polyline. */
        static final Color CLOCK_COLOR = new Color(0x1E, 0x7B, 0x34);

        private static final Color AXIS_COLOR = new Color(0x40, 0x40, 0x40);
        private static final int LEFT = 56;
        private static final int RIGHT = 16;
        private static final int TOP = 40;
        private static final int BOTTOM = 44;
        private static final int MARKER = 3;

        private BeladyModel.Result result;
        private Messages messages;

        CurveComponent() {
            setOpaque(true);
            Color background = UIManager.getColor("Panel.background");
            setBackground(background != null ? background : Color.WHITE);
            setPreferredSize(new Dimension(420, 300));
        }

        void setData(BeladyModel.Result newResult, Messages newMessages) {
            result = newResult;
            messages = newMessages;
            repaint();
        }

        void setTexts(Messages newMessages) {
            messages = newMessages;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            int width = getWidth();
            int height = getHeight();
            if (result == null || messages == null
                    || width < LEFT + RIGHT + 8
                    || height < TOP + BOTTOM + 8) {
                return;
            }
            int left = LEFT;
            int right = width - RIGHT;
            int top = TOP;
            int bottom = height - BOTTOM;
            int plotWidth = right - left;
            int plotHeight = bottom - top;
            int maxFrames = result.getMaxFrameCount();
            long maxFaults = 1;
            for (ReplacementStrategy strategy : ReplacementStrategy.values()) {
                for (CurvePoint point : result.getPoints(strategy)) {
                    maxFaults = Math.max(maxFaults, point.getPageFaultCount());
                }
            }

            g2.setColor(AXIS_COLOR);
            g2.drawLine(left, top, left, bottom);
            g2.drawLine(left, bottom, right, bottom);
            drawAxisTitles(g2, left, right, top, bottom, plotWidth,
                    maxFrames, maxFaults);
            drawLegend(g2, left);

            for (ReplacementStrategy strategy : ReplacementStrategy.values()) {
                g2.setColor(colorOf(strategy));
                g2.setStroke(new BasicStroke(2f));
                List<CurvePoint> points = result.getPoints(strategy);
                int previousX = -1;
                int previousY = -1;
                for (CurvePoint point : points) {
                    int x = scaleX(point.getFrameCount(), maxFrames,
                            left, plotWidth);
                    int y = scaleY(point.getPageFaultCount(), maxFaults,
                            bottom, plotHeight);
                    if (previousX >= 0) {
                        g2.drawLine(previousX, previousY, x, y);
                    }
                    g2.fillRect(x - MARKER, y - MARKER,
                            2 * MARKER + 1, 2 * MARKER + 1);
                    previousX = x;
                    previousY = y;
                }
            }
        }

        private int scaleX(int frameCount, int maxFrames, int left,
                int plotWidth) {
            if (maxFrames <= 1) {
                return left;
            }
            return left + (frameCount - 1) * plotWidth / (maxFrames - 1);
        }

        private int scaleY(long faults, long maxFaults, int bottom,
                int plotHeight) {
            return bottom - (int) (faults * plotHeight / maxFaults);
        }

        private Color colorOf(ReplacementStrategy strategy) {
            return switch (strategy) {
                case FIFO -> FIFO_COLOR;
                case LRU -> LRU_COLOR;
                case CLOCK -> CLOCK_COLOR;
            };
        }

        private void drawAxisTitles(Graphics2D g2, int left, int right,
                int top, int bottom, int plotWidth, int maxFrames,
                long maxFaults) {
            g2.setColor(AXIS_COLOR);
            FontMetrics metrics = g2.getFontMetrics();
            String xTitle = messages.get("belady.axis.frames");
            g2.drawString(xTitle,
                    left + (plotWidth - metrics.stringWidth(xTitle)) / 2,
                    bottom + metrics.getAscent() + 4);
            String yTitle = messages.get("belady.axis.faults");
            AffineTransform old = g2.getTransform();
            g2.translate(14, bottom);
            g2.rotate(-Math.PI / 2);
            g2.drawString(yTitle,
                    (bottom - top - metrics.stringWidth(yTitle)) / 2, 0);
            g2.setTransform(old);
            g2.drawString("1", left - 3, bottom + metrics.getAscent() + 4);
            g2.drawString(Integer.toString(maxFrames),
                    right - 6, bottom + metrics.getAscent() + 4);
            g2.drawString("0", left - metrics.stringWidth("0") - 4,
                    bottom + 4);
            g2.drawString(Long.toString(maxFaults),
                    left - 34, top + metrics.getAscent());
        }

        private void drawLegend(Graphics2D g2, int left) {
            FontMetrics metrics = g2.getFontMetrics();
            int y = 18;
            int x = left;
            for (ReplacementStrategy strategy
                    : ReplacementStrategy.values()) {
                g2.setColor(colorOf(strategy));
                g2.setStroke(new BasicStroke(2f));
                g2.drawLine(x, y - 4, x + 18, y - 4);
                g2.setColor(AXIS_COLOR);
                String label = messages.get(legendKey(strategy));
                g2.drawString(label, x + 24, y);
                x += 24 + metrics.stringWidth(label) + 18;
            }
        }

        private String legendKey(ReplacementStrategy strategy) {
            return switch (strategy) {
                case FIFO -> "belady.legend.fifo";
                case LRU -> "belady.legend.lru";
                case CLOCK -> "belady.legend.clock";
            };
        }
    }
}
