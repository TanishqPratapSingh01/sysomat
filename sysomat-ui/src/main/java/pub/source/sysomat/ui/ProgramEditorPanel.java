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
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

/**
 * Swing editor of GUI phase 2. It edits source text only: assembling,
 * compiling, loading a program into the machine and executing it belong
 * to GUI phase 3. The document is never replaced for a language, theme or
 * variant change, so caret, selection and undo history remain intact.
 */
public final class ProgramEditorPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final Font MONO =
            new Font(Font.MONOSPACED, Font.PLAIN, 13);

    /** Application model supplying messages and the visual variant. */
    private final AppModel appModel;
    /** Headless source-language and source-text model. */
    private final ProgramEditorModel editorModel;
    /** Editable source document with syntax attributes. */
    private final JTextPane editor = new JTextPane();
    /** Button for the explicit editor actions. */
    private final JButton newButton = new JButton();
    /** Button for opening a source file. */
    private final JButton openButton = new JButton();
    /** Source-language selector; its items are retexted on locale changes. */
    private final JComboBox<String> languageBox = new JComboBox<>();
    /** Label describing the source-language selector. */
    private final JLabel languageLabel = new JLabel();
    /** Small status line below the document. */
    private final JLabel statusLabel = new JLabel();
    /** Guards document/combo events while the panel applies a new state. */
    private boolean adjusting;
    /** Coalesces highlight requests emitted during document notifications. */
    private boolean highlightPending;

    /**
     * Creates the source editor.
     *
     * @param appModel supplies messages and visual variant, not {@code null}
     * @param editorModel supplies source language and text, not {@code null}
     */
    public ProgramEditorPanel(AppModel appModel,
            ProgramEditorModel editorModel) {
        if (appModel == null || editorModel == null) {
            throw new IllegalArgumentException("models must not be null");
        }
        this.appModel = appModel;
        this.editorModel = editorModel;
        setLayout(new BorderLayout(6, 6));
        buildContent();
        replaceDocument(editorModel.getSource());
        applyTexts();
    }

    /** Re-reads all visible strings without replacing the source document. */
    public void applyTexts() {
        newButton.setText(messages().get("editor.new"));
        openButton.setText(messages().get("editor.open"));
        languageLabel.setText(messages().get("editor.language"));
        adjusting = true;
        try {
            languageBox.removeAllItems();
            languageBox.addItem(messages().get("editor.language.assembler"));
            languageBox.addItem(messages().get("editor.language.sysc"));
            languageBox.setSelectedIndex(editorModel.getLanguage().ordinal());
        } finally {
            adjusting = false;
        }
        highlight();
        updateStatus();
    }

    /**
     * Reapplies syntax colours after a theme or visual-variant change.
     * The document, caret and selection are deliberately left untouched.
     */
    public void applyVariant() {
        highlight();
    }

    /** Starts a new template program in the selected source language. */
    void newProgram() {
        adjusting = true;
        try {
            ProgramEditorModel.Language language = selectedLanguage();
            editorModel.newProgram(language);
            languageBox.setSelectedIndex(language.ordinal());
            replaceDocument(editorModel.getSource());
        } finally {
            adjusting = false;
        }
        highlight();
        updateStatus();
    }

    /**
     * Reads a UTF-8 source file into the editor. This method is separate
     * from the file chooser so the complete load path is headless-testable.
     *
     * @param file source file, not {@code null}
     * @throws IOException if the file cannot be read
     */
    void load(File file) throws IOException {
        if (file == null) {
            throw new IllegalArgumentException("file must not be null");
        }
        String source = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        ProgramEditorModel.Language language = languageFor(file);
        adjusting = true;
        try {
            editorModel.setLanguage(language);
            editorModel.setSource(source);
            languageBox.setSelectedIndex(language.ordinal());
            replaceDocument(source);
        } finally {
            adjusting = false;
        }
        highlight();
        updateStatus();
    }

    private void buildContent() {
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        actions.add(newButton);
        actions.add(openButton);
        actions.add(languageLabel);
        actions.add(languageBox);
        languageLabel.setLabelFor(languageBox);
        add(actions, BorderLayout.NORTH);

        editor.setFont(MONO);
        editor.setEditable(true);
        JScrollPane scroll = new JScrollPane(editor);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll, BorderLayout.CENTER);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        add(statusLabel, BorderLayout.SOUTH);

        newButton.addActionListener(event -> newProgram());
        openButton.addActionListener(event -> openProgram());
        languageBox.addActionListener(event -> languageChanged());
        editor.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                sourceChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                sourceChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                // Attribute-only changes are produced by highlight() itself.
            }
        });
    }

    private void openProgram() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(messages().get("editor.open.title"));
        chooser.setFileFilter(new FileNameExtensionFilter(
                messages().get("editor.filter.source"), "asm", "sysc"));
        if (chooser.showOpenDialog(SwingUtilities.getWindowAncestor(this))
                != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            load(chooser.getSelectedFile());
        } catch (IOException | RuntimeException e) {
            String detail = e.getMessage() == null ? e.toString() : e.getMessage();
            JOptionPane.showMessageDialog(SwingUtilities.getWindowAncestor(this),
                    messages().get("editor.open.failed", detail),
                    messages().get("editor.open.failed.title"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void languageChanged() {
        if (adjusting) {
            return;
        }
        ProgramEditorModel.Language language = selectedLanguage();
        if (language == null) {
            return;
        }
        editorModel.setLanguage(language);
        highlight();
        updateStatus();
    }

    private void sourceChanged() {
        if (adjusting) {
            return;
        }
        editorModel.setSource(editor.getText());
        updateStatus();
        if (!highlightPending) {
            highlightPending = true;
            SwingUtilities.invokeLater(() -> {
                highlightPending = false;
                highlight();
            });
        }
    }

    private ProgramEditorModel.Language selectedLanguage() {
        int index = languageBox.getSelectedIndex();
        ProgramEditorModel.Language[] languages =
                ProgramEditorModel.Language.values();
        return index < 0 || index >= languages.length ? null : languages[index];
    }

    private ProgramEditorModel.Language languageFor(File file) {
        String name = file.getName().toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".sysc")) {
            return ProgramEditorModel.Language.SYSC;
        }
        if (name.endsWith(".asm")) {
            return ProgramEditorModel.Language.ASSEMBLER;
        }
        return editorModel.getLanguage();
    }

    private void replaceDocument(String source) {
        boolean previous = adjusting;
        adjusting = true;
        try {
            editor.setText(source);
            editor.setCaretPosition(0);
        } finally {
            adjusting = previous;
        }
    }

    private void highlight() {
        StyledDocument document = editor.getStyledDocument();
        int length = document.getLength();
        SimpleAttributeSet base = new SimpleAttributeSet();
        StyleConstants.setFontFamily(base, editor.getFont().getFamily());
        StyleConstants.setFontSize(base, editor.getFont().getSize());
        StyleConstants.setForeground(base, editor.getForeground());
        StyleConstants.setBackground(base, editor.getBackground());
        document.setCharacterAttributes(0, length, base, true);
        List<SyntaxHighlighter.Token> tokens = SyntaxHighlighter.highlight(
                editor.getText(), editorModel.getLanguage());
        for (SyntaxHighlighter.Token token : tokens) {
            if (token.getEnd() > length) {
                continue;
            }
            SimpleAttributeSet style = new SimpleAttributeSet();
            StyleConstants.setForeground(style, colorFor(token.getKind()));
            StyleConstants.setBold(style, token.getKind()
                    == SyntaxHighlighter.Kind.KEYWORD
                    || token.getKind() == SyntaxHighlighter.Kind.DIRECTIVE
                    || token.getKind() == SyntaxHighlighter.Kind.LABEL);
            StyleConstants.setItalic(style,
                    token.getKind() == SyntaxHighlighter.Kind.COMMENT);
            document.setCharacterAttributes(token.getStart(),
                    token.getEnd() - token.getStart(), style, false);
        }
    }

    private Color colorFor(SyntaxHighlighter.Kind kind) {
        if (appModel.getVariant() == UiVariant.CRT) {
            return editor.getForeground();
        }
        boolean dark = isDark(editor.getBackground());
        return switch (kind) {
            case KEYWORD -> dark ? new Color(0x80, 0xC0, 0xFF)
                    : new Color(0x00, 0x50, 0xA0);
            case DIRECTIVE -> dark ? new Color(0xFF, 0xC0, 0x70)
                    : new Color(0x90, 0x50, 0x00);
            case REGISTER -> dark ? new Color(0x80, 0xFF, 0xC0)
                    : new Color(0x00, 0x70, 0x60);
            case LABEL -> dark ? new Color(0xE0, 0xA0, 0xFF)
                    : new Color(0x70, 0x30, 0x90);
            case NUMBER -> dark ? new Color(0xFF, 0xA0, 0xA0)
                    : new Color(0xA0, 0x20, 0x20);
            case STRING -> dark ? new Color(0xC0, 0xE0, 0x80)
                    : new Color(0x40, 0x70, 0x20);
            case COMMENT -> isDark(editor.getBackground())
                    ? new Color(0x90, 0xA0, 0x90) : new Color(0x60, 0x70, 0x60);
            case OPERATOR -> editor.getForeground();
        };
    }

    private static boolean isDark(Color color) {
        return (color.getRed() * 299 + color.getGreen() * 587
                + color.getBlue() * 114) / 1000 < 128;
    }

    private void updateStatus() {
        String language = messages().get(editorModel.getLanguage()
                == ProgramEditorModel.Language.SYSC
                ? "editor.language.sysc" : "editor.language.assembler");
        statusLabel.setText(messages().get("editor.status", language,
                editor.getText().length()));
    }

    private Messages messages() {
        return appModel.getMessages();
    }
}
