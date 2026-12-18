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

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads the packaged user manuals and makes their embedded images available
 * to Swing's HTML editor kit. The editor kit does not implement the
 * {@code data:} URL protocol, so each PNG is written beside a rewritten HTML
 * copy in a temporary directory. Both languages are prepared so that the
 * cross-language links continue to work.
 */
final class ManualSupport {

    static final String GERMAN_PAGE = "user-manual.html";
    static final String ENGLISH_PAGE = "user-manual-en.html";

    private static final Pattern EMBEDDED_PNG = Pattern.compile(
            "src=\"data:image/png;base64,([^\"]+)\"");
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'
    };

    private ManualSupport() {
    }

    /**
     * Prepares both manuals in a new temporary directory.
     *
     * @param locale preferred manual language
     * @return a closeable bundle containing both HTML pages
     * @throws IOException if a resource or image cannot be read or written
     */
    static Bundle open(Locale locale) throws IOException {
        Path directory = Files.createTempDirectory("sysomat-manual-");
        try {
            Path german = extract("/docs/user-manual.html", directory,
                    GERMAN_PAGE, "de");
            Path english = extract("/docs/user-manual-en.html", directory,
                    ENGLISH_PAGE, "en");
            return new Bundle(directory, german, english, locale);
        } catch (IOException | RuntimeException e) {
            try {
                deleteRecursively(directory);
            } catch (IOException cleanup) {
                e.addSuppressed(cleanup);
            }
            throw e;
        }
    }

    private static Path extract(String resource, Path directory,
            String pageName, String prefix) throws IOException {
        String source = readResource(resource);
        Matcher matcher = EMBEDDED_PNG.matcher(source);
        StringBuffer rewritten = new StringBuffer();
        int imageNumber = 0;
        while (matcher.find()) {
            imageNumber++;
            byte[] image;
            try {
                image = Base64.getDecoder().decode(matcher.group(1));
            } catch (IllegalArgumentException e) {
                throw new IOException("Invalid embedded PNG in " + resource, e);
            }
            if (!hasPngSignature(image)) {
                throw new IOException("Invalid PNG signature in " + resource);
            }
            String fileName = prefix + "-image-" + imageNumber + ".png";
            Files.write(directory.resolve(fileName), image);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(
                    "src=\"" + fileName + "\""));
        }
        matcher.appendTail(rewritten);
        Path page = directory.resolve(pageName);
        Files.write(page, rewritten.toString().getBytes(
                java.nio.charset.StandardCharsets.UTF_8));
        return page;
    }

    private static String readResource(String resource) throws IOException {
        try (InputStream input = ManualSupport.class
                .getResourceAsStream(resource)) {
            if (input == null) {
                throw new IOException("Missing manual resource " + resource);
            }
            return new String(input.readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private static boolean hasPngSignature(byte[] data) {
        if (data.length < PNG_SIGNATURE.length) {
            return false;
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (data[i] != PNG_SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file,
                    BasicFileAttributes attributes) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory,
                    IOException failure) throws IOException {
                if (failure != null) {
                    throw failure;
                }
                Files.deleteIfExists(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** A temporary pair of HTML pages and their extracted images. */
    static final class Bundle implements AutoCloseable {
        private final Path directory;
        private final Path german;
        private final Path english;
        private final Locale locale;

        private Bundle(Path directory, Path german, Path english,
                Locale requestedLocale) {
            this.directory = directory;
            this.german = german;
            this.english = english;
            this.locale = Messages.normalize(requestedLocale);
        }

        Path page(Locale requestedLocale) {
            return Locale.GERMAN.equals(Messages.normalize(requestedLocale))
                    ? german : english;
        }

        Path page(String fileName) {
            if (GERMAN_PAGE.equals(fileName)) {
                return german;
            }
            if (ENGLISH_PAGE.equals(fileName)) {
                return english;
            }
            throw new IllegalArgumentException("Not a manual page: " + fileName);
        }

        Path currentPage() {
            return page(locale);
        }

        Path directory() {
            return directory;
        }

        @Override
        public void close() throws IOException {
            deleteRecursively(directory);
        }
    }
}
