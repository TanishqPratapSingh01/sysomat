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

import java.util.Locale;

import org.junit.jupiter.api.Test;

/** Headless checks for the main window status bar. */
class StatusLabelTest {

    @Test
    void retranslateLastActionWithItsOriginalArguments() {
        Messages english = Messages.forLocale(Locale.ENGLISH);
        Messages german = Messages.forLocale(Locale.GERMAN);
        StatusLabel label = new StatusLabel();
        label.applyTexts(english);
        assertEquals("Ready", label.getText());

        label.showStatus(english, "status.saved", "demo.sysomat");
        assertEquals("Session saved: demo.sysomat", label.getText());
        label.applyTexts(german);
        assertEquals("Session gespeichert: demo.sysomat", label.getText());
        label.applyTexts(english);
        assertEquals("Session saved: demo.sysomat", label.getText());

        label.showStatus(english, "status.new");
        label.applyTexts(german);
        assertEquals("Neue Maschine erstellt", label.getText());
    }
}
