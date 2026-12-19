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

/**
 * Visual surface variant of the Swing application (task T9.4).
 * The enum is headless; colours, fonts and the CRT overlay are applied
 * by the Swing layer.
 */
public enum UiVariant {
    /** The existing normal user interface. */
    NORMAL,
    /** A retro colour scheme without the CRT overlay. */
    RETRO,
    /** Dark phosphor colours, pixel-style fonts and scanlines. */
    CRT
}
