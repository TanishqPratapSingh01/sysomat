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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import pub.source.sysomat.lang.Loader;
import pub.source.sysomat.ui.PageFaultStatsModel.Sample;

/** Headless rendering tests for {@link PageFaultChart}. */
class PageFaultChartTest {

    @Test
    void renderDrawsGlobalProcessAndWorkingSetSeries() {
        Loader loader = TestMachines.sampleLoader();
        int pid = loader.getKernel().getRunning().getPid();
        int cr3 = loader.getKernel().getRunning().getContext().getCr3();
        PageFaultStatsModel model = new PageFaultStatsModel(loader);
        model.onPageAccess(cr3, 7, 50);
        model.onPageFault(cr3, 7, 50);
        model.onPageFault(0x0BAD0000, 9, 60);
        loader.getCpu().setLogicalTime(100);
        model.refresh();

        PageFaultChart chart = new PageFaultChart();
        chart.setData(model.getSamples(), pid,
                Messages.forLocale(Locale.ENGLISH));
        BufferedImage image = chart.render(640, 480);

        assertEquals(640, image.getWidth());
        assertEquals(480, image.getHeight());
        assertTrue(containsColor(image, PageFaultChart.GLOBAL_COLOR),
                "the global rate series is painted");
        assertTrue(containsColor(image, PageFaultChart.PROCESS_COLOR),
                "the selected-process rate series is painted");
        assertTrue(containsColor(image, PageFaultChart.WORKING_SET_COLOR),
                "the selected-process working set is painted");
    }

    @Test
    void emptyDataAndInvalidArgumentsAreHandled() {
        PageFaultChart chart = new PageFaultChart();
        Messages messages = Messages.forLocale(Locale.GERMAN);
        chart.setData(List.of(), 0, messages);
        BufferedImage image = chart.render(320, 240);
        assertEquals(320, image.getWidth());
        assertThrows(IllegalArgumentException.class,
                () -> chart.render(0, 100));
        assertThrows(IllegalArgumentException.class,
                () -> chart.render(100, -1));
        assertThrows(IllegalArgumentException.class,
                () -> chart.setData(null, 0, messages));
        List<Sample> samples = List.of();
        assertThrows(IllegalArgumentException.class,
                () -> chart.setData(samples, 0, null));
    }

    private static boolean containsColor(BufferedImage image, Color color) {
        int rgb = color.getRGB();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) == rgb) {
                    return true;
                }
            }
        }
        return false;
    }
}
