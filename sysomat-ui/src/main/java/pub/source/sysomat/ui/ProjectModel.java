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

import java.util.ArrayList;
import java.util.List;

/**
 * Headless project model of GUI-4. A project contains multiple independently
 * editable documents. Each document has a component kind, a display name and
 * its own {@link ProgramEditorModel}; selecting a document never changes the
 * source of another document. Installing a component into the simulated OS is
 * deliberately a later phase.
 */
final class ProjectModel {

    /** Kinds of source documents shown in the project tree. */
    enum Kind {
        PROGRAM,
        SCHEDULER,
        PAGE_REPLACEMENT,
        TRAP_HANDLER
    }

    /** One named, independently editable project document. */
    static final class Document {

        private final String name;
        private final Kind kind;
        private final ProgramEditorModel model;

        private Document(String name, Kind kind,
                ProgramEditorModel model) {
            this.name = name;
            this.kind = kind;
            this.model = model;
        }

        String getName() {
            return name;
        }

        Kind getKind() {
            return kind;
        }

        ProgramEditorModel getModel() {
            return model;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private final List<Document> documents = new ArrayList<>();
    private Document selected;

    /**
     * Creates a project with one initial user program.
     *
     * @param initialName localized display name of the initial document
     */
    ProjectModel(String initialName) {
        if (initialName == null || initialName.isEmpty()) {
            throw new IllegalArgumentException("initialName must not be empty");
        }
        selected = new Document(initialName, Kind.PROGRAM,
                new ProgramEditorModel());
        documents.add(selected);
    }

    /**
     * Adds a new independently editable document and requests its first build.
     *
     * @param name display name, not {@code null}
     * @param kind component kind, not {@code null}
     * @param language source language, not {@code null}
     * @param source initial source text, not {@code null}
     * @return the new document
     */
    Document addDocument(String name, Kind kind,
            ProgramEditorModel.Language language, String source) {
        if (name == null || name.isEmpty() || kind == null || language == null
                || source == null) {
            throw new IllegalArgumentException("invalid document arguments");
        }
        ProgramEditorModel model = new ProgramEditorModel(language, source);
        model.requestBuild();
        Document document = new Document(name, kind, model);
        documents.add(document);
        return document;
    }

    /**
     * Selects an existing document.
     *
     * @param document document from this project, not {@code null}
     */
    void select(Document document) {
        if (document == null || !documents.contains(document)) {
            throw new IllegalArgumentException("document does not belong to project");
        }
        selected = document;
    }

    /** @return the selected document, never {@code null} */
    Document getSelected() {
        return selected;
    }

    /** @return an immutable snapshot of all documents in insertion order */
    List<Document> getDocuments() {
        return List.copyOf(documents);
    }
}
