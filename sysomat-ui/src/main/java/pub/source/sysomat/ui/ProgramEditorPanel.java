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
    /** Headless source-language and source-text model of the selected document. */
    private ProgramEditorModel editorModel;
    /** Whether the selected document is read-only system information. */
    private boolean readOnly;
    /** Editable source document with syntax attributes. */
    private final JTextPane editor = new JTextPane();
    /** Button for the explicit editor actions. */
    private final JButton newButton = new JButton();
    /** Button for opening a source file. */
    private final JButton openButton = new JButton();
    /** Button for checking source correctness without loading a machine. */
    private final JButton checkButton = new JButton();
    /** Button installing the selected scheduler module (GUI-5). */
    private final JButton installButton = new JButton();
    /** Button removing the installed scheduler module (GUI-5). */
    private final JButton resetButton = new JButton();
    /** Source-language selector; its items are retexted on locale changes. */
    private final JComboBox<String> languageBox = new JComboBox<>();
    /** Label describing the source-language selector. */
    private final JLabel languageLabel = new JLabel();
    /** Small status line below the document. */
    private final JLabel statusLabel = new JLabel();
    /** Inline build/check error message below the status line. */
    private final JLabel messageLabel = new JLabel();
    /** One-based error line, zero when no error is displayed. */
    private int errorLine;
    /** One-based error column shown in the inline message. */
    private int errorColumn;
    /** Error detail, {@code null} when no error is displayed. */
    private String errorDetail;
    /** Callback for the explicit check action. */
    private Runnable checkHandler = () -> { };
    /** Callback installing the scheduler module of this document. */
    private Runnable installHandler = () -> { };
    /** Callback removing the installed scheduler module. */
    private Runnable resetHandler = () -> { };
    /** Whether the scheduler-module buttons are shown (GUI-5). */
    private boolean moduleActionsVisible;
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

    /**
     * Sets the callback for the explicit source-check button.
     *
     * @param handler action to run, not {@code null}
     */
    void setCheckHandler(Runnable handler) {
        if (handler == null) {
            throw new IllegalArgumentException("handler must not be null");
        }
        checkHandler = handler;
    }

    /**
     * Sets the callbacks of the GUI-5 scheduler-module buttons. The
     * install action compiles the document and loads the module into
     * the running machine; the reset action restores the Java
     * standard scheduler.
     *
     * @param installHandler install action, not {@code null}
     * @param resetHandler   reset action, not {@code null}
     */
    void setModuleHandlers(Runnable installHandler, Runnable resetHandler) {
        if (installHandler == null || resetHandler == null) {
            throw new IllegalArgumentException("handlers must not be null");
        }
        this.installHandler = installHandler;
        this.resetHandler = resetHandler;
    }

    /**
     * Shows or hides the scheduler-module buttons. The main window
     * calls this with the kind of the selected project document; only
     * scheduler documents get the buttons (GUI-5).
     *
     * @param visible whether the buttons are shown
     */
    void setModuleActionsVisible(boolean visible) {
        moduleActionsVisible = visible;
        installButton.setVisible(visible);
        resetButton.setVisible(visible);
        updateModuleButtons();
    }

    /**
     * Enables the install button only for an editable SysC scheduler
     * document; the reset button follows the visibility alone because
     * it acts on the machine, not on the document text.
     */
    private void updateModuleButtons() {
        installButton.setEnabled(moduleActionsVisible && !readOnly
                && editorModel.getLanguage()
                        == ProgramEditorModel.Language.SYSC);
        resetButton.setEnabled(moduleActionsVisible);
        installButton.setToolTipText(messages().get(
                installButton.isEnabled()
                        ? "editor.module.install.tip"
                        : "editor.module.install.disabled"));
        resetButton.setToolTipText(messages().get("editor.module.reset.tip"));
    }

    /**
     * Shows another project document. The previous document keeps its model,
     * so edits made in different documents are not lost during a switch.
     *
     * @param model selected document model, not {@code null}
     */
    void setModel(ProgramEditorModel model) {
        setModel(model, true);
    }

    /**
     * Shows another project document and selects its editability.
     *
     * @param model selected document model, not {@code null}
     * @param editable whether the document may be changed
     */
    void setModel(ProgramEditorModel model, boolean editable) {
        if (model == null) {
            throw new IllegalArgumentException("model must not be null");
        }
        if (editorModel == model && readOnly == !editable) {
            return;
        }
        editorModel = model;
        readOnly = !editable;
        editor.setEditable(editable);
        replaceDocument(model.getSource());
        applyTexts();
    }

    /** Reloads a read-only system document after its information changes. */
    void refreshReadOnlyModel() {
        if (readOnly) {
            replaceDocument(editorModel.getSource());
            applyTexts();
        }
    }

    /** Re-reads all visible strings without replacing the source document. */
    public void applyTexts() {
        newButton.setText(messages().get("editor.new"));
        openButton.setText(messages().get("editor.open"));
        checkButton.setText(messages().get("editor.check"));
        installButton.setText(messages().get("editor.module.install"));
        resetButton.setText(messages().get("editor.module.reset"));
        languageLabel.setText(messages().get("editor.language"));
        newButton.setEnabled(!readOnly);
        openButton.setEnabled(!readOnly);
        checkButton.setEnabled(!readOnly);
        languageBox.setEnabled(!readOnly);
        adjusting = true;
        try {
            languageBox.removeAllItems();
            if (readOnly) {
                languageBox.addItem(messages().get("editor.language.text"));
                languageBox.setSelectedIndex(0);
            } else {
                languageBox.addItem(messages().get("editor.language.assembler"));
                languageBox.addItem(messages().get("editor.language.sysc"));
                languageBox.setSelectedIndex(editorModel.getLanguage().ordinal());
            }
        } finally {
            adjusting = false;
        }
        updateModuleButtons();
        if (errorDetail != null) {
            messageLabel.setText(messages().get("editor.error", errorLine,
                    errorColumn, errorDetail));
            messageLabel.setForeground(errorColor());
        }
        highlight();
        updateStatus();
    }

    /**
     * Reapplies syntax colours after a theme or visual-variant change.
     * The document, caret and selection are deliberately left untouched.
     */
    public void applyVariant() {
        if (errorDetail != null) {
            messageLabel.setForeground(errorColor());
        }
        highlight();
    }

    /** Shows a successful source check without changing the machine. */
    void showBuildSuccess() {
        clearBuildError();
        statusLabel.setText(messages().get("editor.check.success"));
    }

    /** Shows the GUI-5 status line after a successful module install. */
    void showModuleInstalled() {
        clearBuildError();
        statusLabel.setText(messages().get("editor.module.installed"));
    }

    /** Shows a positioned build error directly in the editor. */
    void showBuildError(ProgramBuildException error) {
        showBuildError(error.getLine(), error.getColumn(), error.getDetail());
    }

    /** Shows an arbitrary build error directly in the editor. */
    void showBuildError(int line, int column, String detail) {
        errorLine = Math.max(1, line);
        errorColumn = Math.max(1, column);
        errorDetail = detail == null ? "" : detail;
        messageLabel.setText(messages().get("editor.error", errorLine,
                errorColumn, errorDetail));
        messageLabel.setForeground(errorColor());
        messageLabel.setVisible(true);
        statusLabel.setText(messages().get("editor.check.failed"));
        highlight();
    }

    /** Clears the inline error and its source-line highlight. */
    void clearBuildError() {
        resetError();
        highlight();
    }

    /** Starts a new template program in the selected source language. */
    void newProgram() {
        if (readOnly) {
            return;
        }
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
        if (readOnly) {
            return;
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
        updateModuleButtons();
        highlight();
        updateStatus();
    }

    private void buildContent() {
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        actions.add(newButton);
        actions.add(openButton);
        actions.add(checkButton);
        actions.add(installButton);
        actions.add(resetButton);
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
        messageLabel.setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 6));
        messageLabel.setVisible(false);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(statusLabel, BorderLayout.NORTH);
        bottom.add(messageLabel, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);

        newButton.addActionListener(event -> newProgram());
        openButton.addActionListener(event -> openProgram());
        checkButton.addActionListener(event -> checkHandler.run());
        installButton.addActionListener(event -> installHandler.run());
        resetButton.addActionListener(event -> resetHandler.run());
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
        if (readOnly || adjusting) {
            return;
        }
        ProgramEditorModel.Language language = selectedLanguage();
        if (language == null) {
            return;
        }
        resetError();
        editorModel.setLanguage(language);
        updateModuleButtons();
        highlight();
        updateStatus();
    }

    private void sourceChanged() {
        if (readOnly || adjusting) {
            return;
        }
        resetError();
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
        resetError();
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
        if (readOnly) {
            return;
        }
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
        if (errorLine > 0) {
            int[] range = lineRange(editor.getText(), errorLine);
            if (range != null && range[1] > range[0]) {
                SimpleAttributeSet errorStyle = new SimpleAttributeSet();
                StyleConstants.setBackground(errorStyle, errorBackground());
                document.setCharacterAttributes(range[0], range[1] - range[0],
                        errorStyle, false);
            }
        }
    }

    private void resetError() {
        errorLine = 0;
        errorColumn = 0;
        errorDetail = null;
        messageLabel.setVisible(false);
    }

    private Color errorColor() {
        return isDark(editor.getBackground())
                ? new Color(0xFF, 0x90, 0x90) : new Color(0xA0, 0x20, 0x20);
    }

    private Color errorBackground() {
        if (appModel.getVariant() == UiVariant.CRT) {
            return new Color(0x10, 0x30, 0x10);
        }
        return isDark(editor.getBackground())
                ? new Color(0x50, 0x20, 0x20) : new Color(0xFF, 0xE0, 0xE0);
    }

    private static int[] lineRange(String text, int line) {
        int currentLine = 1;
        int lineStart = 0;
        for (int index = 0; index < text.length(); index++) {
            if (text.charAt(index) != '\n') {
                continue;
            }
            if (currentLine == line) {
                return new int[] {lineStart, index};
            }
            currentLine++;
            lineStart = index + 1;
        }
        return new int[] {lineStart, text.length()};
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
        if (readOnly) {
            statusLabel.setText(messages().get("editor.readOnly"));
            return;
        }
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
