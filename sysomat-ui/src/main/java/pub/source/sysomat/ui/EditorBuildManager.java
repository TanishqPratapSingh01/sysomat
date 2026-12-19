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

import java.util.function.Consumer;

import pub.source.sysomat.lang.Loader;

/**
 * Coordinates the GUI-3 editor build with the machine controller. Building
 * happens without the machine write lock; only a successful build pauses and
 * replaces the current machine. A source error is reported and cancels the
 * requested Step/Start without changing the old loader.
 */
final class EditorBuildManager {

    private final AppModel model;
    private final MachineController controller;
    private final ProgramEditorModel editor;
    private final Consumer<ProgramBuildException> errorHandler;
    private final Runnable builtHandler;

    EditorBuildManager(AppModel model, MachineController controller,
            ProgramEditorModel editor,
            Consumer<ProgramBuildException> errorHandler,
            Runnable builtHandler) {
        if (model == null || controller == null || editor == null
                || errorHandler == null || builtHandler == null) {
            throw new IllegalArgumentException("arguments must not be null");
        }
        this.model = model;
        this.controller = controller;
        this.editor = editor;
        this.errorHandler = errorHandler;
        this.builtHandler = builtHandler;
    }

    /**
     * Checks the current editor source without loading or running a machine.
     *
     * @return {@code null} on success, otherwise the positioned build error
     */
    ProgramBuildException check() {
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
