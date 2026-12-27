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

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import pub.source.sysomat.machine.EventLog;

/**
 * The retained, unfiltered suffix of the event stream. Sequences are
 * consecutive, so only the first is stored. Generations are local to a
 * running UI and must never be copied from another session.
 */
record EventHistory(List<EventListModel.Record> records, int stepStart,
        int stepCount, int cursor, long selected) {
    static final EventHistory EMPTY = new EventHistory(List.of(), 0, 0, -1, -1);
    private static final int MAX_TEXT_BYTES = 16 * 1024 * 1024;

    EventHistory {
        records = List.copyOf(records);
        long first = records.isEmpty() ? 1 : records.get(0).getSequence();
        validate(records.size(), first, stepStart, stepCount, cursor, selected);
    }

    private static void validate(int count, long first, int start, int length,
            int cursor, long selected) {
        if (count < 0 || count > EventListModel.DEFAULT_CAPACITY
                || first < 1 || first > Long.MAX_VALUE - count - EventListModel.DEFAULT_CAPACITY
                || start < 0 || start > count || length < 0 || length > count - start
                || cursor < -1 || cursor >= length
                || (selected != -1 && (selected < first || selected >= first + count))) {
            throw new IllegalArgumentException("invalid session event range");
        }
    }

    void write(DataOutputStream out) throws IOException {
        out.writeInt(records.size());
        out.writeLong(records.get(0).getSequence());
        out.writeInt(stepStart);
        out.writeInt(stepCount);
        out.writeInt(cursor);
        out.writeLong(selected);
        int remaining = MAX_TEXT_BYTES;
        for (EventListModel.Record record : records) {
            out.writeLong(record.getLogicalTime());
            out.writeUTF(record.getKind().name());
            byte[] text = record.getText().getBytes(StandardCharsets.UTF_8);
            if (text.length > remaining) {
                throw new IllegalArgumentException("session event text too large");
            }
            remaining -= text.length;
            out.writeInt(text.length);
            out.write(text);
        }
    }

    static EventHistory read(DataInputStream in) throws IOException {
        int count = in.readInt();
        long first = in.readLong();
        int start = in.readInt();
        int length = in.readInt();
        int cursor = in.readInt();
        long selected = in.readLong();
        validate(count, first, start, length, cursor, selected);
        List<EventListModel.Record> records = new ArrayList<>(count);
        var decoder = StandardCharsets.UTF_8.newDecoder();
        int remaining = MAX_TEXT_BYTES;
        for (int i = 0; i < count; i++) {
            long time = in.readLong();
            EventLog.Entry.Kind kind = EventLog.Entry.Kind.valueOf(in.readUTF());
            int size = in.readInt();
            if (time < 0 || size < 0 || size > remaining || size > in.available()) {
                throw new IllegalArgumentException("invalid session event");
            }
            remaining -= size;
            byte[] text = new byte[size];
            in.readFully(text);
            records.add(new EventListModel.Record(first + i, time, kind,
                    decoder.decode(ByteBuffer.wrap(text)).toString(), 0));
        }
        return new EventHistory(records, start, length, cursor, selected);
    }
}
