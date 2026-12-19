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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import pub.source.sysomat.kernel.Process;
import pub.source.sysomat.lang.Loader;

/** Tests for the GUI-3 editor-build/controller coordination. */
class EditorBuildManagerTest {

    @Test
    @DisplayName("a successful build replaces the machine and clears build demand")
    void successfulBuildReplacesMachine() throws Exception {
        Loader old = TestMachines.sampleLoader();
        AppModel model = new AppModel(Locale.GERMAN, Theme.LIGHT, old);
        ProgramEditorModel editor = new ProgramEditorModel(
                ProgramEditorModel.Language.ASSEMBLER, "old");
        List<ProgramBuildException> errors = new ArrayList<>();
        AtomicInteger built = new AtomicInteger();
        try (MachineController controller = new MachineController(old)) {
            bindController(model, controller);
            EditorBuildManager manager = new EditorBuildManager(model,
                    controller, editor, errors::add, built::incrementAndGet);

            assertTrue(manager.prepare());
            assertSame(old, model.getLoader());
            assertEquals(0, built.get());

            old.getCpu().step();
            long oldTime = old.getCpu().getLogicalTime();
            editor.setSource("section .text\nstart:\n"
                    + "    mov eax, 1\n    mov ebx, 42\n    int 0x80\n");
            assertTrue(manager.prepare());

            assertNotSame(old, model.getLoader());
            assertFalse(editor.isBuildRequired());
            assertEquals(1, built.get());
            assertTrue(errors.isEmpty());
            assertEquals(oldTime, old.getCpu().getLogicalTime());
            Process process = model.getLoader().getKernel().getRunning();
            model.getLoader().getCpu().run(20);
            assertEquals(42, process.getExitCode());
        }
    }

    @Test
    @DisplayName("check compiles without replacing or loading the current machine")
    void checkDoesNotReplaceMachine() throws Exception {
        Loader old = TestMachines.sampleLoader();
        AppModel model = new AppModel(Locale.GERMAN, Theme.LIGHT, old);
        ProgramEditorModel editor = new ProgramEditorModel(
                ProgramEditorModel.Language.ASSEMBLER, "old");
        editor.setSource("section .text\nstart: nop\n");
        List<ProgramBuildException> errors = new ArrayList<>();
        AtomicInteger built = new AtomicInteger();
        try (MachineController controller = new MachineController(old)) {
            bindController(model, controller);
            EditorBuildManager manager = new EditorBuildManager(model,
                    controller, editor, errors::add, built::incrementAndGet);

            assertEquals(null, manager.check());

            assertSame(old, model.getLoader());
            assertTrue(editor.isBuildRequired());
            assertEquals(0, built.get());
            assertTrue(errors.isEmpty());
        }
    }

    @Test
    @DisplayName("a build error keeps the old loader and reports its position")
    void failedBuildKeepsOldMachine() throws Exception {
        Loader old = TestMachines.sampleLoader();
        old.getCpu().step();
        long oldTime = old.getCpu().getLogicalTime();
        AppModel model = new AppModel(Locale.GERMAN, Theme.LIGHT, old);
        ProgramEditorModel editor = new ProgramEditorModel(
                ProgramEditorModel.Language.ASSEMBLER, "old");
        List<ProgramBuildException> errors = new ArrayList<>();
        try (MachineController controller = new MachineController(old)) {
            bindController(model, controller);
            EditorBuildManager manager = new EditorBuildManager(model,
                    controller, editor, errors::add, () -> { });
            editor.setSource("section .text\nstart:\n    mov eax, missing\n");

            assertEquals(3, manager.check().getLine());
            assertFalse(manager.prepare());

            assertSame(old, model.getLoader());
            assertTrue(editor.isBuildRequired());
            assertEquals(oldTime, old.getCpu().getLogicalTime());
            assertEquals(1, errors.size());
            assertEquals(3, errors.get(0).getLine());
            assertEquals(1, errors.get(0).getColumn());

            controller.step();
            controller.awaitIdle();
            assertEquals(oldTime + 1, old.getCpu().getLogicalTime());
        }
    }

    @Test
    @DisplayName("an OS component document is never loaded as a user program")
    void nonProgramDocumentIsNotLoaded() throws Exception {
        Loader old = TestMachines.sampleLoader();
        AppModel model = new AppModel(Locale.GERMAN, Theme.LIGHT, old);
        ProgramEditorModel editor = new ProgramEditorModel(
                ProgramEditorModel.Language.SYSC, "int main() { return 0; }");
        editor.requestBuild();
        AtomicBoolean program = new AtomicBoolean(false);
        List<ProgramBuildException> errors = new ArrayList<>();
        try (MachineController controller = new MachineController(old)) {
            bindController(model, controller);
            EditorBuildManager manager = new EditorBuildManager(model,
                    controller, () -> editor, program::get, errors::add,
                    () -> { });

            assertFalse(manager.prepare());

            assertSame(old, model.getLoader());
            assertEquals(1, errors.size());
            assertTrue(errors.get(0).getDetail().contains("später"));
        }
    }

    @Test
    @DisplayName("the supplier builds the currently selected project document")
    void supplierFollowsSelectedDocument() throws Exception {
        Loader old = TestMachines.sampleLoader();
        AppModel model = new AppModel(Locale.GERMAN, Theme.LIGHT, old);
        ProgramEditorModel first = new ProgramEditorModel(
                ProgramEditorModel.Language.ASSEMBLER, "old");
        ProgramEditorModel second = new ProgramEditorModel(
                ProgramEditorModel.Language.ASSEMBLER,
                "section .text\nstart:\n"
                        + "    mov eax, 1\n    mov ebx, 42\n    int 0x80\n");
        second.requestBuild();
        AtomicReference<ProgramEditorModel> selected =
                new AtomicReference<>(first);
        AtomicInteger built = new AtomicInteger();
        try (MachineController controller = new MachineController(old)) {
            bindController(model, controller);
            EditorBuildManager manager = new EditorBuildManager(model,
                    controller, selected::get, error -> { },
                    built::incrementAndGet);

            selected.set(second);
            assertEquals(null, manager.check());
            assertTrue(manager.prepare());

            assertNotSame(old, model.getLoader());
            assertFalse(second.isBuildRequired());
            assertEquals(1, built.get());
        }
    }

    private static void bindController(AppModel model,
            MachineController controller) {
        model.addPropertyChangeListener(event -> {
            if (AppModel.PROP_SESSION.equals(event.getPropertyName())) {
                controller.setLoader(model.getLoader());
            }
        });
    }
}
