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

import java.awt.BorderLayout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.swing.JEditorPane;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.event.HyperlinkEvent;
import javax.swing.text.html.HTMLDocument;

/** A read-only HTML view of the packaged user manual. */
final class ManualPanel extends JPanel implements AutoCloseable {

    private static final long serialVersionUID = 1L;

    private final JEditorPane editorPane;
    private Messages messages;
    private ManualSupport.Bundle bundle;
    private Path currentPage;

    /**
     * @param messages messages for the initially selected language
     * @throws IOException if the manual resources cannot be prepared
     */
    ManualPanel(Messages messages) throws IOException {
        super(new BorderLayout());
        this.messages = messages;
        this.bundle = ManualSupport.open(messages.getLocale());
        this.editorPane = new JEditorPane();
        this.editorPane.setEditable(false);
        this.editorPane.setContentType("text/html");
        this.editorPane.addHyperlinkListener(this::followLink);
        add(new JScrollPane(editorPane), BorderLayout.CENTER);
        try {
            loadPage(bundle.currentPage());
        } catch (IOException | RuntimeException e) {
            try {
                bundle.close();
            } catch (IOException cleanup) {
                e.addSuppressed(cleanup);
            }
            throw e;
        }
    }

    /**
     * Switches the displayed manual when the application language changes.
     *
     * @param updated current application messages
     * @throws IOException if the other language cannot be prepared
     */
    void setMessages(Messages updated) throws IOException {
        if (messages.getLocale().equals(updated.getLocale())) {
            messages = updated;
            return;
        }
        ManualSupport.Bundle replacement = ManualSupport.open(
                updated.getLocale());
        try {
            loadPage(replacement, replacement.currentPage());
        } catch (IOException | RuntimeException e) {
            try {
                replacement.close();
            } catch (IOException cleanup) {
                e.addSuppressed(cleanup);
            }
            throw e;
        }
        ManualSupport.Bundle previous = bundle;
        bundle = replacement;
        messages = updated;
        previous.close();
    }

    /** Releases the temporary files held by this panel. */
    @Override
    public void close() throws IOException {
        bundle.close();
    }

    JEditorPane editorPane() {
        return editorPane;
    }

    Path currentPage() {
        return currentPage;
    }

    private void loadPage(Path page) throws IOException {
        loadPage(bundle, page);
    }

    private void loadPage(ManualSupport.Bundle targetBundle, Path page)
            throws IOException {
        editorPane.setText(Files.readString(page, StandardCharsets.UTF_8));
        if (editorPane.getDocument() instanceof HTMLDocument) {
            ((HTMLDocument) editorPane.getDocument()).setBase(
                    page.toUri().toURL());
        }
        currentPage = page;
        if (targetBundle == bundle) {
            editorPane.setCaretPosition(0);
        }
    }

    private void followLink(HyperlinkEvent event) {
        if (event.getEventType() != HyperlinkEvent.EventType.ACTIVATED) {
            return;
        }
        String target = event.getDescription();
        if (target == null || target.isEmpty()) {
            return;
        }
        if (target.startsWith("#")) {
            scrollToAnchor(target.substring(1));
            return;
        }
        int hash = target.indexOf('#');
        String pageName = hash < 0 ? target : target.substring(0, hash);
        int slash = Math.max(pageName.lastIndexOf('/'),
                pageName.lastIndexOf('\\'));
        if (slash >= 0) {
            pageName = pageName.substring(slash + 1);
        }
        if (ManualSupport.GERMAN_PAGE.equals(pageName)
                || ManualSupport.ENGLISH_PAGE.equals(pageName)) {
            try {
                loadPage(bundle.page(pageName));
                if (hash >= 0) {
                    scrollToAnchor(target.substring(hash + 1));
                }
            } catch (IOException e) {
                showError(e);
            }
            return;
        }
        JOptionPane.showMessageDialog(this,
                messages.get("manual.external.note"),
                messages.get("manual.title"),
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void scrollToAnchor(String anchor) {
        SwingUtilities.invokeLater(() -> editorPane.scrollToReference(anchor));
    }

    private void showError(IOException error) {
        JOptionPane.showMessageDialog(this, String.valueOf(error.getMessage()),
                messages.get("manual.failed"), JOptionPane.ERROR_MESSAGE);
    }
}
