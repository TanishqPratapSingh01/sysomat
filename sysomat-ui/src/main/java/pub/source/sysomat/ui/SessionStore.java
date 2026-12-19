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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;

import pub.source.sysomat.lang.MachineSnapshot;

/**
 * Serialises a session (task T7.1): a machine snapshot (task T5.4,
 * {@link MachineSnapshot}) together with the view settings language,
 * colour theme and visual variant. The byte form is versioned; file
 * access lives in this UI module because AGENTS.md section 3.2 keeps
 * file I/O out of core and lang.
 *
 * <p>Version 1 has the original form (big-endian, as written by
 * {@link DataOutputStream}):</p>
 * <pre>
 * int    magic           {@link #SESSION_MAGIC}
 * int    version         1
 * utf    locale language tag ("de" or "en")
 * utf    theme name      ("LIGHT" or "DARK")
 * int    snapshot length
 * byte[] machine snapshot
 * </pre>
 *
 * <p>Version 2 inserts a UTF variant name after the theme and otherwise
 * uses the same fields. Version 1 remains readable and means
 * {@link UiVariant#NORMAL}.</p>
 */
public final class SessionStore {

    /** Magic of the session form, ASCII "SES1". */
    public static final int SESSION_MAGIC = 0x53455331;
    /** Version of the original session form. */
    public static final int SESSION_VERSION = 1;
    /** Version of the session form with a visual variant. */
    public static final int SESSION_VERSION_VARIANT = 2;

    private SessionStore() {
    }

    /**
     * Builds a version 1 session bytes without a visual variant.
     *
     * @param locale   the interface language to store
     * @param theme    the colour theme to store
     * @param snapshot the machine snapshot bytes, not {@code null}
     * @return the session bytes
     * @throws IllegalArgumentException if the snapshot is {@code null}
     */
    public static byte[] save(Locale locale, Theme theme,
            byte[] snapshot) {
        return write(locale, theme, null, snapshot, SESSION_VERSION);
    }

    /**
     * Builds a version 2 session including the visual variant.
     *
     * @param locale   the interface language to store
     * @param theme    the colour theme to store
     * @param variant  the visual variant, {@code null} selects NORMAL
     * @param snapshot the machine snapshot bytes, not {@code null}
     * @return the session bytes
     * @throws IllegalArgumentException if the snapshot is {@code null}
     */
    public static byte[] saveWithVariant(Locale locale, Theme theme,
            UiVariant variant, byte[] snapshot) {
        return write(locale, theme,
                variant == null ? UiVariant.NORMAL : variant, snapshot,
                SESSION_VERSION_VARIANT);
    }

    private static byte[] write(Locale locale, Theme theme,
            UiVariant variant, byte[] snapshot, int version) {
        if (snapshot == null) {
            throw new IllegalArgumentException(
                    "snapshot must not be null");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        try {
            out.writeInt(SESSION_MAGIC);
            out.writeInt(version);
            out.writeUTF(locale == null ? "en" : locale.getLanguage());
            out.writeUTF((theme == null ? Theme.LIGHT : theme).name());
            if (version == SESSION_VERSION_VARIANT) {
                out.writeUTF((variant == null ? UiVariant.NORMAL
                        : variant).name());
            }
            out.writeInt(snapshot.length);
            out.write(snapshot);
        } catch (IOException e) {
            // A ByteArrayOutputStream never fails; this cannot happen.
            throw new IllegalStateException(
                    "session serialization failed", e);
        }
        return bytes.toByteArray();
    }

    /**
     * Reads version 1 or version 2 session bytes back.
     *
     * @param data the session bytes
     * @return the restored session data
     * @throws IllegalArgumentException if the data is malformed or of
     *         an unknown version
     */
    public static SessionData load(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException(
                    "session data must not be null");
        }
        DataInputStream in = new DataInputStream(
                new ByteArrayInputStream(data));
        try {
            int magic = in.readInt();
            int version = in.readInt();
            if (magic != SESSION_MAGIC
                    || (version != SESSION_VERSION
                            && version != SESSION_VERSION_VARIANT)) {
                throw new IllegalArgumentException(
                        "unknown session format: magic=0x"
                                + Integer.toHexString(magic)
                                + " version=" + version);
            }
            Locale locale = Locale.forLanguageTag(in.readUTF());
            Theme theme = Theme.valueOf(in.readUTF());
            UiVariant variant = version == SESSION_VERSION_VARIANT
                    ? UiVariant.valueOf(in.readUTF()) : UiVariant.NORMAL;
            byte[] snapshot = new byte[in.readInt()];
            in.readFully(snapshot);
            return new SessionData(locale, theme, variant, snapshot);
        } catch (IOException e) {
            throw new IllegalArgumentException("session truncated", e);
        }
    }

    /**
     * Writes session bytes to a file. The UI module may touch files
     * (AGENTS.md section 3.2).
     *
     * @param file the target file
     * @param data the session bytes
     * @throws IOException if the file cannot be written
     */
    public static void write(File file, byte[] data)
            throws IOException {
        Files.write(file.toPath(), data);
    }

    /**
     * Reads session bytes from a file.
     *
     * @param file the source file
     * @return the session bytes
     * @throws IOException if the file cannot be read
     */
    public static byte[] read(File file) throws IOException {
        return Files.readAllBytes(file.toPath());
    }

    /**
     * The restored content of a session: language, theme, visual variant
     * and machine snapshot.
     */
    public static final class SessionData {

        private final Locale locale;
        private final Theme theme;
        private final UiVariant variant;
        private final byte[] snapshot;

        SessionData(Locale locale, Theme theme, byte[] snapshot) {
            this(locale, theme, UiVariant.NORMAL, snapshot);
        }

        SessionData(Locale locale, Theme theme, UiVariant variant,
                byte[] snapshot) {
            this.locale = locale;
            this.theme = theme;
            this.variant = variant;
            this.snapshot = snapshot;
        }

        /**
         * Returns the interface language stored in this session.
         *
         * @return the stored interface language
         */
        public Locale getLocale() {
            return locale;
        }

        /**
         * Returns the colour theme stored in this session.
         *
         * @return the stored colour theme
         */
        public Theme getTheme() {
            return theme;
        }

        /**
         * Returns the visual variant stored in this session.
         *
         * @return the stored visual variant; version 1 returns NORMAL
         */
        public UiVariant getVariant() {
            return variant;
        }

        /**
         * Returns the machine snapshot stored in this session.
         *
         * @return the machine snapshot bytes
         */
        public byte[] getSnapshot() {
            return snapshot;
        }
    }
}
