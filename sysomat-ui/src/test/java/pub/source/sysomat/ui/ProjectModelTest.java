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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Headless tests for the GUI-4 project and document models. */
class ProjectModelTest {

    @Test
    @DisplayName("documents have independent source, language and build state")
    void documentsAreIndependent() {
        ProjectModel project = new ProjectModel("Program 1");
        ProjectModel.Document initial = project.getSelected();
        ProjectModel.Document scheduler = project.addDocument("Scheduler",
                ProjectModel.Kind.SCHEDULER,
                ProgramEditorModel.Language.SYSC, "int main() { return 0; }");

        assertNotSame(initial.getModel(), scheduler.getModel());
        assertEquals(ProjectModel.Kind.PROGRAM, initial.getKind());
        assertEquals(ProjectModel.Kind.SCHEDULER, scheduler.getKind());
        assertTrue(scheduler.getModel().isBuildRequired());
        scheduler.getModel().setSource("int main() { return 1; }");
        assertEquals("Program 1", initial.getName());
        assertTrue(initial.getModel().getSource().contains("section .text"));
    }

    @Test
    @DisplayName("selection and document snapshots are validated")
    void selectionAndSnapshotsAreValidated() {
        ProjectModel project = new ProjectModel("Program 1");
        ProjectModel.Document document = project.addDocument("Scheduler",
                ProjectModel.Kind.SCHEDULER,
                ProgramEditorModel.Language.ASSEMBLER, "section .text");
        ProjectModel other = new ProjectModel("Other");

        project.select(document);
        assertSame(document, project.getSelected());
        assertEquals(2, project.getDocuments().size());
        assertThrows(UnsupportedOperationException.class,
                () -> project.getDocuments().add(document));
        assertThrows(IllegalArgumentException.class,
                () -> project.select(other.getSelected()));
        assertThrows(IllegalArgumentException.class,
                () -> project.select(null));
    }

    @Test
    @DisplayName("read-only system documents update without build demand")
    void readOnlyDocumentsCanBeUpdated() {
        ProjectModel project = new ProjectModel("Program 1");
        ProjectModel.Document system = project.addReadOnlyDocument(
                "Scheduler (System)", ProjectModel.Kind.SCHEDULER,
                ProgramEditorModel.Language.ASSEMBLER, "old");

        assertFalse(system.isEditable());
        assertFalse(system.getModel().isBuildRequired());
        project.updateReadOnlyDocument(system, "Scheduler (System)", "new");
        assertEquals("new", system.getModel().getSource());
        assertFalse(system.getModel().isBuildRequired());

        ProjectModel.Document program = project.getSelected();
        assertThrows(IllegalArgumentException.class,
                () -> project.updateReadOnlyDocument(program, "name", "text"));
    }
}
