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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;

/**
 * Serialises a session (task T7.1): a machine snapshot (task T5.4,
 * {@link MachineSnapshot}) together with the view settings language
 * and theme. The byte form is versioned; file access lives in this UI
 * module because AGENTS.md section 3.2 keeps file I/O out of core and
 * lang.
 *
 * <p>Form (big-endian, as written by {@link DataOutputStream}):</p>
 * <pre>
 * int    magic           {@link #SESSION_MAGIC}
 * int    version         {@link #SESSION_VERSION}
 * utf    locale language tag ("de" or "en")
 * utf    theme name      ("LIGHT" or "DARK")
 * int    snapshot length
 * byte[] machine snapshot
 * </pre>
 */
public final class SessionStore {

    /** Magic of the session form, ASCII "SES1". */
    public static final int SESSION_MAGIC = 0x53455331;
    /** Version of the session form. */
    public static final int SESSION_VERSION = 1;

    private SessionStore() {
    }

    /**
     * Builds the session bytes.
     *
     * @param locale   the interface language to store
     * @param theme    the colour theme to store
     * @param snapshot the machine snapshot bytes, not {@code null}
     * @return the session bytes
     * @throws IllegalArgumentException if the snapshot is
     *         {@code null}
     */
    public static byte[] save(Locale locale, Theme theme,
            byte[] snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException(
                    "snapshot must not be null");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        try {
            out.writeInt(SESSION_MAGIC);
            out.writeInt(SESSION_VERSION);
            out.writeUTF(locale == null ? "en" : locale.getLanguage());
            out.writeUTF((theme == null ? Theme.LIGHT : theme).name());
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
     * Reads the session bytes back.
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
            if (magic != SESSION_MAGIC || version != SESSION_VERSION) {
                throw new IllegalArgumentException(
                        "unknown session format: magic=0x"
                                + Integer.toHexString(magic)
                                + " version=" + version);
            }
            Locale locale = Locale.forLanguageTag(in.readUTF());
            Theme theme = Theme.valueOf(in.readUTF());
            byte[] snapshot = new byte[in.readInt()];
            in.readFully(snapshot);
            return new SessionData(locale, theme, snapshot);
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
     * The restored content of a session: language, theme and machine
     * snapshot.
     */
    public static final class SessionData {

        private final Locale locale;
        private final Theme theme;
        private final byte[] snapshot;

        SessionData(Locale locale, Theme theme, byte[] snapshot) {
            this.locale = locale;
            this.theme = theme;
            this.snapshot = snapshot;
        }

        /**
         * @return the stored interface language
         */
        public Locale getLocale() {
            return locale;
        }

        /**
         * @return the stored colour theme
         */
        public Theme getTheme() {
            return theme;
        }

        /**
         * @return the machine snapshot bytes
         */
        public byte[] getSnapshot() {
            return snapshot;
        }
    }
}