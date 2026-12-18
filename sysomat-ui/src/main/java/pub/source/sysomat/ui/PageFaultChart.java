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
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.UIManager;

import pub.source.sysomat.ui.PageFaultStatsModel.ProcessStats;
import pub.source.sysomat.ui.PageFaultStatsModel.Sample;

/**
 * The live page-fault chart of task T8.3: two labelled plots over the
 * logical time — the global and selected-process fault rate (per 1000
 * ticks) on top and the selected-process working-set size below. All
 * natural-language texts come from the message bundle; the component
 * paints without any external chart dependency and can render itself
 * into a {@link BufferedImage} for the PNG export.
 *
 * <p>The data are the immutable {@link Sample} list of {@link
 * PageFaultStatsModel}; the component never touches the machine.</p>
 */
final class PageFaultChart extends JComponent {

    private static final long serialVersionUID = 1L;

    /** The colour of the global fault-rate polyline. */
    static final Color GLOBAL_COLOR = new Color(0xC0, 0x39, 0x2B);
    /** The colour of the selected-process fault-rate polyline. */
    static final Color PROCESS_COLOR = new Color(0x1F, 0x4E, 0xC4);
    /** The colour of the working-set polyline. */
    static final Color WORKING_SET_COLOR = new Color(0x1E, 0x7B, 0x34);

    private static final Color AXIS_COLOR = new Color(0x40, 0x40, 0x40);
    private static final int LEFT = 64;
    private static final int RIGHT = 16;
    private static final int LEGEND = 22;
    private static final int TIME_AXIS = 34;
    private static final int MARKER = 2;

    private List<Sample> samples = List.of();
    private int selectedPid;
    private Messages messages;

    PageFaultChart() {
        setOpaque(true);
        Color background = UIManager.getColor("Panel.background");
        setBackground(background != null ? background : Color.WHITE);
        setPreferredSize(new Dimension(480, 360));
    }

    /**
     * Publishes new data and texts.
     *
     * @param newSamples  the retained samples, oldest first
     * @param newSelectedPid the process whose series are drawn, 0 for
     *        global only
     * @param newMessages the interface texts, not {@code null}
     */
    void setData(List<Sample> newSamples, int newSelectedPid,
            Messages newMessages) {
        if (newSamples == null || newMessages == null) {
            throw new IllegalArgumentException(
                    "samples and messages must not be null");
        }
        samples = List.copyOf(newSamples);
        selectedPid = newSelectedPid;
        messages = newMessages;
        repaint();
    }

    /**
     * Renders the current data into a new image, used for the PNG
     * export.
     *
     * @param width  the image width, at least 1
     * @param height the image height, at least 1
     * @return the rendered image
     * @throws IllegalArgumentException if a dimension is not positive
     */
    BufferedImage render(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "dimensions must be positive: " + width + "x" + height);
        }
        BufferedImage image = new BufferedImage(
                width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = image.createGraphics();
        try {
            Color background = getBackground();
            g2.setColor(background != null ? background : Color.WHITE);
            g2.fillRect(0, 0, width, height);
            paintChart(g2, width, height);
        } finally {
            g2.dispose();
        }
        return image;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        paintChart((Graphics2D) g, getWidth(), getHeight());
    }

    private void paintChart(Graphics2D g2, int width, int height) {
        Messages texts = messages;
        if (texts == null || width < LEFT + RIGHT + 16
                || height < LEGEND + TIME_AXIS + 32) {
            return;
        }
        if (samples.isEmpty()) {
            g2.setColor(AXIS_COLOR);
            FontMetrics metrics = g2.getFontMetrics();
            String noData = texts.get("pagefault.noData");
            g2.drawString(noData, Math.max(4,
                    (width - metrics.stringWidth(noData)) / 2),
                    height / 2);
            return;
        }
        long minTime = samples.get(0).getLogicalTime();
        long maxTime = samples.get(samples.size() - 1).getLogicalTime();
        if (maxTime <= minTime) {
            maxTime = minTime + 1;
        }
        double maxRate = 0.0;
        int maxWorkingSet = 0;
        for (Sample sample : samples) {
            maxRate = Math.max(maxRate, sample.getGlobalRatePer1000Ticks());
            ProcessStats process = sample.getProcess(selectedPid);
            if (process != null) {
                maxRate = Math.max(maxRate, process.getRatePer1000Ticks());
                maxWorkingSet = Math.max(maxWorkingSet,
                        process.getWorkingSetSize());
            }
        }
        double rateTop = maxRate > 0.0 ? maxRate : 1.0;
        int workingSetTop = Math.max(1, maxWorkingSet);

        int plotHeight = (height - LEGEND - TIME_AXIS) / 2;
        int rateTopY = LEGEND + 4;
        int rateBottomY = LEGEND + plotHeight;
        int setTopY = rateBottomY + 8;
        int setBottomY = setTopY + plotHeight - 8;
        int right = width - RIGHT;

        drawLegend(g2, texts, LEFT);
        drawPlotFrame(g2, texts, LEFT, right, rateTopY, rateBottomY,
                texts.get("pagefault.rateAxis"),
                formatRate(rateTop), minTime, maxTime, false);
        drawPlotFrame(g2, texts, LEFT, right, setTopY, setBottomY,
                texts.get("pagefault.workingSetAxis"),
                Integer.toString(workingSetTop), minTime, maxTime, true);

        drawRateSeries(g2, LEFT, right, rateTopY, rateBottomY,
                minTime, maxTime, rateTop);
        drawWorkingSetSeries(g2, LEFT, right, setTopY, setBottomY,
                minTime, maxTime, workingSetTop);
    }

    private void drawLegend(Graphics2D g2, Messages texts, int left) {
        FontMetrics metrics = g2.getFontMetrics();
        int y = 15;
        int x = left;
        x = drawLegendEntry(g2, metrics, x, y, GLOBAL_COLOR,
                texts.get("pagefault.legend.global"));
        if (selectedPid != 0) {
            drawLegendEntry(g2, metrics, x, y, PROCESS_COLOR,
                    texts.get("pagefault.legend.process", selectedPid));
        }
    }

    private int drawLegendEntry(Graphics2D g2, FontMetrics metrics,
            int x, int y, Color color, String label) {
        g2.setColor(color);
        g2.setStroke(new BasicStroke(2f));
        g2.drawLine(x, y - 4, x + 18, y - 4);
        g2.setColor(AXIS_COLOR);
        g2.drawString(label, x + 24, y);
        return x + 24 + metrics.stringWidth(label) + 18;
    }

    /**
     * Draws the axes of one plot with the y-axis title, the y extremes
     * and — for the lower plot — the time axis with its title.
     */
    private void drawPlotFrame(Graphics2D g2, Messages texts, int left,
            int right, int top, int bottom, String yTitle, String yTop,
            long minTime, long maxTime, boolean withTimeAxis) {
        g2.setColor(AXIS_COLOR);
        g2.setStroke(new BasicStroke(1f));
        g2.drawLine(left, top, left, bottom);
        g2.drawLine(left, bottom, right, bottom);
        FontMetrics metrics = g2.getFontMetrics();
        g2.drawString("0", left - metrics.stringWidth("0") - 4,
                bottom + 4);
        g2.drawString(yTop, left - metrics.stringWidth(yTop) - 4,
                top + metrics.getAscent());
        AffineTransform old = g2.getTransform();
        g2.translate(14, bottom);
        g2.rotate(-Math.PI / 2);
        g2.drawString(yTitle,
                (bottom - top - metrics.stringWidth(yTitle)) / 2, 0);
        g2.setTransform(old);
        if (withTimeAxis) {
            String min = Long.toString(minTime);
            String max = Long.toString(maxTime);
            g2.drawString(min, left, bottom + metrics.getAscent() + 4);
            g2.drawString(max, right - metrics.stringWidth(max),
                    bottom + metrics.getAscent() + 4);
            String xTitle = texts.get("pagefault.timeAxis");
            g2.drawString(xTitle,
                    left + (right - left - metrics.stringWidth(xTitle)) / 2,
                    bottom + metrics.getAscent() + 18);
        }
    }

    private void drawRateSeries(Graphics2D g2, int left, int right,
            int top, int bottom, long minTime, long maxTime,
            double rateTop) {
        int plotWidth = right - left;
        int plotHeight = bottom - top;
        g2.setStroke(new BasicStroke(2f));
        int previousX = -1;
        int previousY = -1;
        g2.setColor(GLOBAL_COLOR);
        for (Sample sample : samples) {
            int x = scaleX(sample.getLogicalTime(), minTime, maxTime,
                    left, plotWidth);
            int y = scaleY(sample.getGlobalRatePer1000Ticks(), rateTop,
                    bottom, plotHeight);
            if (previousX >= 0) {
                g2.drawLine(previousX, previousY, x, y);
            }
            g2.fillRect(x - MARKER, y - MARKER,
                    2 * MARKER + 1, 2 * MARKER + 1);
            previousX = x;
            previousY = y;
        }
        if (selectedPid == 0) {
            return;
        }
        g2.setColor(PROCESS_COLOR);
        previousX = -1;
        previousY = -1;
        for (Sample sample : samples) {
            ProcessStats process = sample.getProcess(selectedPid);
            if (process == null) {
                previousX = -1;
                continue;
            }
            int x = scaleX(sample.getLogicalTime(), minTime, maxTime,
                    left, plotWidth);
            int y = scaleY(process.getRatePer1000Ticks(), rateTop,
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

    private void drawWorkingSetSeries(Graphics2D g2, int left, int right,
            int top, int bottom, long minTime, long maxTime,
            int workingSetTop) {
        if (selectedPid == 0) {
            return;
        }
        int plotWidth = right - left;
        int plotHeight = bottom - top;
        g2.setColor(WORKING_SET_COLOR);
        g2.setStroke(new BasicStroke(2f));
        int previousX = -1;
        int previousY = -1;
        for (Sample sample : samples) {
            ProcessStats process = sample.getProcess(selectedPid);
            if (process == null) {
                previousX = -1;
                continue;
            }
            int x = scaleX(sample.getLogicalTime(), minTime, maxTime,
                    left, plotWidth);
            int y = bottom - (int) (process.getWorkingSetSize()
                    * (double) plotHeight / workingSetTop);
            if (previousX >= 0) {
                g2.drawLine(previousX, previousY, x, y);
            }
            g2.fillRect(x - MARKER, y - MARKER,
                    2 * MARKER + 1, 2 * MARKER + 1);
            previousX = x;
            previousY = y;
        }
    }

    private static int scaleX(long time, long minTime, long maxTime,
            int left, int plotWidth) {
        return left + (int) ((time - minTime) * (double) plotWidth
                / (maxTime - minTime));
    }

    private static int scaleY(double value, double top, int bottom,
            int plotHeight) {
        return bottom - (int) (value * plotHeight / top);
    }

    private static String formatRate(double rate) {
        return String.format(java.util.Locale.ROOT, "%.1f", rate);
    }
}
