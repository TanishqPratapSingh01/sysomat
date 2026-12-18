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

import de.hawhhamburg.sysomat.machine.EventLog;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;
import javax.swing.AbstractListModel;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The thin Swing event list of task T7.3. Filtering, bounding and event
 * selection live in {@link EventListModel}; this panel only supplies
 * filter controls and a virtualized {@link JList}.
 */
public final class EventPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final Font MONO =
            new Font(Font.MONOSPACED, Font.PLAIN, 12);

    private static final EventLog.Entry.Kind[] KINDS = {
            null,
            EventLog.Entry.Kind.REGISTER_WRITE,
            EventLog.Entry.Kind.MEMORY_READ,
            EventLog.Entry.Kind.MEMORY_WRITE,
            EventLog.Entry.Kind.STATE_CHANGE,
            EventLog.Entry.Kind.EXTERNAL};
    private static final String[] KIND_KEYS = {
            "event.filter.all",
            "event.filter.register",
            "event.filter.memoryRead",
            "event.filter.memoryWrite",
            "event.filter.state",
            "event.filter.external"};

    private final AppModel model;
    private final EventListModel events;
    private final JComboBox<String> kindFilter = new JComboBox<>();
    private final JTextField textFilter = new JTextField(18);
    private final JLabel kindCaption = new JLabel();
    private final JLabel textCaption = new JLabel();
    private final JLabel countLabel = new JLabel();
    private final JLabel selectionLabel = new JLabel();
    private final JList<String> eventList;
    private final SwingEventListModel listModel;

    private long lastSelectedSequence = -1;
    private boolean updatingSelection;

    /**
     * @param model the application model supplying messages
     * @param events the shared event model, not {@code null}
     */
    public EventPanel(AppModel model, EventListModel events) {
        if (model == null || events == null) {
            throw new IllegalArgumentException(
                    "model and events must not be null");
        }
        this.model = model;
        this.events = events;
        setLayout(new BorderLayout());

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        filters.add(kindCaption);
        filters.add(kindFilter);
        filters.add(textCaption);
        filters.add(textFilter);
        filters.add(countLabel);
        add(filters, BorderLayout.NORTH);

        listModel = new SwingEventListModel();
        eventList = new JList<>(listModel);
        eventList.setFont(MONO);
        eventList.setFixedCellHeight(18);
        eventList.addListSelectionListener(event -> {
            if (event.getValueIsAdjusting() || updatingSelection) {
                return;
            }
            int row = eventList.getSelectedIndex();
            if (row >= 0 && row < listModel.getSize()) {
                events.select(listModel.getRecordAt(row).getSequence());
            } else {
                events.clearSelection();
            }
            lastSelectedSequence = events.getSelectedSequence();
            updateSelectionLabel();
        });
        add(new JScrollPane(eventList), BorderLayout.CENTER);
        add(selectionLabel, BorderLayout.SOUTH);

        kindFilter.addActionListener(event -> applyFilter());
        textFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                applyFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                applyFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                applyFilter();
            }
        });
        applyTexts();
        refresh();
    }

    /** Re-reads all visible filter and status texts. */
    public void applyTexts() {
        Messages messages = model.getMessages();
        int selected = Math.max(0, kindFilter.getSelectedIndex());
        kindFilter.removeAllItems();
        for (String key : KIND_KEYS) {
            kindFilter.addItem(messages.get(key));
        }
        kindFilter.setSelectedIndex(Math.min(selected, KINDS.length - 1));
        kindCaption.setText(messages.get("event.filter.kind"));
        textCaption.setText(messages.get("event.filter.text"));
        textFilter.setToolTipText(messages.get("event.filter.text.tip"));
        applyFilter();
    }

    private void applyFilter() {
        int selected = Math.max(0, kindFilter.getSelectedIndex());
        events.setFilter(KINDS[selected], textFilter.getText());
        refresh();
    }

    /** Updates rows, count, selection and selected-event detail. */
    public void refresh() {
        updatingSelection = true;
        try {
            doRefresh();
        } finally {
            updatingSelection = false;
        }
    }

    private void doRefresh() {
        List<EventListModel.Record> snapshot = events.getVisibleRecords();
        listModel.updateSnapshot(snapshot);
        int size = snapshot.size();
        long selectedSequence = events.getSelectedSequence();
        int selectedRow = indexOf(snapshot, selectedSequence);
        if (selectedRow >= 0) {
            if (eventList.getSelectedIndex() != selectedRow) {
                eventList.setSelectedIndex(selectedRow);
            }
        } else if (eventList.getSelectedIndex() >= 0) {
            eventList.clearSelection();
        }
        if (selectedSequence != lastSelectedSequence) {
            if (selectedRow >= 0) {
                eventList.ensureIndexIsVisible(selectedRow);
            }
            lastSelectedSequence = selectedSequence;
        }

        Messages messages = model.getMessages();
        countLabel.setText(messages.get("event.count", size, events.size()));
        updateSelectionLabel();
    }

    private static int indexOf(List<EventListModel.Record> snapshot,
            long sequence) {
        for (int i = 0; i < snapshot.size(); i++) {
            if (snapshot.get(i).getSequence() == sequence) {
                return i;
            }
        }
        return -1;
    }

    private void updateSelectionLabel() {
        EventListModel.Record selected = events.getSelectedRecord();
        selectionLabel.setText(selected == null
                ? model.getMessages().get("event.noSelection")
                : model.getMessages().get("event.selected", selected.format()));
    }

    /** List model with one stable snapshot per refresh and precise events. */
    private final class SwingEventListModel extends AbstractListModel<String> {
        private static final long serialVersionUID = 1L;

        private List<EventListModel.Record> snapshot = List.of();

        @Override
        public int getSize() {
            return snapshot.size();
        }

        @Override
        public String getElementAt(int index) {
            return snapshot.get(index).format();
        }

        EventListModel.Record getRecordAt(int index) {
            return snapshot.get(index);
        }

        void updateSnapshot(List<EventListModel.Record> updated) {
            List<EventListModel.Record> previous = snapshot;
            if (sameSequences(previous, updated)) {
                snapshot = updated;
                return;
            }
            if (previous.size() == updated.size()) {
                snapshot = updated;
                if (!updated.isEmpty()) {
                    fireContentsChanged(this, 0, updated.size() - 1);
                }
                return;
            }
            if (isPrefix(previous, updated)) {
                snapshot = updated;
                fireIntervalAdded(this, previous.size(), updated.size() - 1);
                return;
            }

            // Arbitrary filter/eviction changes are a full replacement.
            // Publish the intermediate empty size required by the removal
            // event, then the new size required by the addition event.
            snapshot = List.of();
            if (!previous.isEmpty()) {
                fireIntervalRemoved(this, 0, previous.size() - 1);
            }
            snapshot = updated;
            if (!updated.isEmpty()) {
                fireIntervalAdded(this, 0, updated.size() - 1);
            }
        }

        private static boolean sameSequences(
                List<EventListModel.Record> first,
                List<EventListModel.Record> second) {
            if (first.size() != second.size()) {
                return false;
            }
            for (int i = 0; i < first.size(); i++) {
                if (first.get(i).getSequence() != second.get(i).getSequence()) {
                    return false;
                }
            }
            return true;
        }

        private static boolean isPrefix(List<EventListModel.Record> prefix,
                List<EventListModel.Record> rows) {
            if (prefix.size() > rows.size()) {
                return false;
            }
            for (int i = 0; i < prefix.size(); i++) {
                if (prefix.get(i).getSequence() != rows.get(i).getSequence()) {
                    return false;
                }
            }
            return true;
        }
    }
}