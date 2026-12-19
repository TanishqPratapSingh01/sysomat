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

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import pub.source.sysomat.lang.Loader;

/**
 * Coordinates the GUI-3 editor build with the machine controller. Building
 * happens without the machine write lock; only a successful build pauses and
 * replaces the current machine. A source error is reported and cancels the
 * requested Step/Start without changing the old loader. GUI-4 rejects
 * Step/Start for OS-component documents until their installation phase.
 *
 * <p>GUI-4 supplies the currently selected project document through a
 * supplier. The fixed-model constructor remains available for the original
 * GUI-3 tests and callers.</p>
 */
final class EditorBuildManager {

    private final AppModel model;
    private final MachineController controller;
    private final Supplier<ProgramEditorModel> editorSupplier;
    /** Whether the selected document is a user program that may be loaded. */
    private final BooleanSupplier programDocument;
    private final Consumer<ProgramBuildException> errorHandler;
    private final Runnable builtHandler;

    EditorBuildManager(AppModel model, MachineController controller,
            ProgramEditorModel editor,
            Consumer<ProgramBuildException> errorHandler,
            Runnable builtHandler) {
        this(model, controller, fixedEditor(editor), errorHandler, builtHandler);
    }

    private static Supplier<ProgramEditorModel> fixedEditor(
            ProgramEditorModel editor) {
        if (editor == null) {
            throw new IllegalArgumentException("editor must not be null");
        }
        return () -> editor;
    }

    EditorBuildManager(AppModel model, MachineController controller,
            Supplier<ProgramEditorModel> editorSupplier,
            Consumer<ProgramBuildException> errorHandler,
            Runnable builtHandler) {
        this(model, controller, editorSupplier, () -> true,
                errorHandler, builtHandler);
    }

    EditorBuildManager(AppModel model, MachineController controller,
            Supplier<ProgramEditorModel> editorSupplier,
            BooleanSupplier programDocument,
            Consumer<ProgramBuildException> errorHandler,
            Runnable builtHandler) {
        if (model == null || controller == null || editorSupplier == null
                || programDocument == null || errorHandler == null
                || builtHandler == null) {
            throw new IllegalArgumentException("arguments must not be null");
        }
        this.model = model;
        this.controller = controller;
        this.editorSupplier = editorSupplier;
        this.programDocument = programDocument;
        this.errorHandler = errorHandler;
        this.builtHandler = builtHandler;
    }

    private ProgramEditorModel editor() {
        ProgramEditorModel editor = editorSupplier.get();
        if (editor == null) {
            throw new IllegalStateException("selected editor model is null");
        }
        return editor;
    }

    /**
     * Checks the current editor source without loading or running a machine.
     *
     * @return {@code null} on success, otherwise the positioned build error
     */
    ProgramBuildException check() {
        ProgramEditorModel editor = editor();
        try {
            ProgramBuilder.check(editor.getLanguage(), editor.getSource());
            return null;
        } catch (ProgramBuildException e) {
            return e;
        }
    }

    /**
     * Prepares a changed editor program for Step/Start.
     *
     * @return {@code true} when the requested action may proceed
     */
    boolean prepare() {
        if (!programDocument.getAsBoolean()) {
            errorHandler.accept(new ProgramBuildException(1, 1,
                    model.getMessages().get("editor.component.notProgram"), null));
            return false;
        }
        ProgramEditorModel editor = editor();
        if (!editor.isBuildRequired()) {
            return true;
        }
        try {
            ProgramBuilder.Configuration configuration = controller.readValue(
                    () -> ProgramBuilder.configurationOf(model.getLoader()));
            Loader built = ProgramBuilder.build(editor.getLanguage(),
                    editor.getSource(), configuration);
            controller.pauseAndWait();
            model.replaceMachine(built);
            editor.markBuilt();
            builtHandler.run();
            return true;
        } catch (ProgramBuildException e) {
            errorHandler.accept(e);
            return false;
        }
    }
}
