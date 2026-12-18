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
package pub.source.sysomat.machine.devices;

import pub.source.sysomat.machine.MemoryBus;
import pub.source.sysomat.machine.MemoryRangeException;

/**
 * The swap device of AGENTS.md section 4.5: the backing store for
 * pages that do not fit into the physical frame pool. It has a fixed
 * number of slots, each holding one page of {@value #PAGE_SIZE} bytes.
 *
 * <p>Registers: {@code 0} slot, {@code 1} physical frame address,
 * {@code 2} command, {@code 3} status (read-only). Writing the command
 * register acts synchronously with the write: command
 * {@value #COMMAND_PAGE_IN} copies the slot into the frame, command
 * {@value #COMMAND_PAGE_OUT} copies the frame into the slot. The
 * status register then holds the result of the last command:
 * {@link #STATUS_OK}, or the reason why the command did not run.</p>
 *
 * <p>Unlike the other devices this one moves page data, so it holds a
 * reference to the RAM bus it copies to and from. It never touches the
 * CPU. The Java kernel may also call {@link #pageIn} and
 * {@link #pageOut} directly; the register path and those methods have
 * identical effect.</p>
 */
public class SwapDevice implements Device {

    /** The page size the device moves, in bytes. */
    public static final int PAGE_SIZE = 4096;

    /** Register index of the slot. */
    public static final int REG_SLOT = 0;
    /** Register index of the physical frame address. */
    public static final int REG_FRAME = 1;
    /** Register index of the command; writes act synchronously. */
    public static final int REG_COMMAND = 2;
    /** Register index of the status, read-only. */
    public static final int REG_STATUS = 3;

    /** Command: load the slot into the frame (page in). */
    public static final int COMMAND_PAGE_IN = 1;
    /** Command: store the frame into the slot (page out). */
    public static final int COMMAND_PAGE_OUT = 2;

    /** Status: the last command ran. */
    public static final int STATUS_OK = 0;
    /** Status: the slot is out of range. */
    public static final int STATUS_INVALID_SLOT = 1;
    /** Status: the frame is not a page-aligned address inside the RAM. */
    public static final int STATUS_INVALID_FRAME = 2;
    /** Status: the command value is neither page in nor page out. */
    public static final int STATUS_INVALID_COMMAND = 3;

    private static final int PORT_BASE = 0x70;
    private static final int MMIO_BASE = 0xF0002000;

    private final int slotCount;
    private final MemoryBus ram;
    private final byte[] storage;
    private int slot;
    private int frame;
    private int status = STATUS_OK;

    /**
     * Creates a swap device with the given number of slots, backed by
     * the given RAM bus.
     *
     * @param slotCount the number of swap slots, at least 1
     * @param ram       the RAM the pages are copied to and from; never
     *                  {@code null}
     * @throws IllegalArgumentException if the arguments are invalid
     */
    public SwapDevice(int slotCount, MemoryBus ram) {
        if (slotCount < 1) {
            throw new IllegalArgumentException(
                    "swap slot count must be positive: " + slotCount);
        }
        if (ram == null) {
            throw new IllegalArgumentException("ram must not be null");
        }
        this.slotCount = slotCount;
        this.ram = ram;
        this.storage = new byte[slotCount * PAGE_SIZE];
    }

    /** {@inheritDoc} */
    @Override
    public int getPortBase() {
        return PORT_BASE;
    }

    /** {@inheritDoc} */
    @Override
    public int getMmioBase() {
        return MMIO_BASE;
    }

    /** {@inheritDoc} */
    @Override
    public int getRegisterCount() {
        return 4;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Reading {@link #REG_COMMAND} returns the status of the last
     * command, like reading {@link #REG_STATUS}.
     *
     * @throws IllegalArgumentException if the register index is out of
     *         range
     */
    @Override
    public int readRegister(int index) {
        switch (index) {
            case REG_SLOT:
                return slot;
            case REG_FRAME:
                return frame;
            case REG_COMMAND:
                return status;
            case REG_STATUS:
                return status;
            default:
                throw new IllegalArgumentException(
                        "swap register out of range: " + index);
        }
    }

    /**
     * {@inheritDoc}
     *
     * <p>Writing {@link #REG_COMMAND} runs the command synchronously and
     * updates the status register; writing {@link #REG_STATUS} is
     * ignored (read-only).
     *
     * @throws IllegalArgumentException if the register index is out of
     *         range
     */
    @Override
    public void writeRegister(int index, int value) {
        switch (index) {
            case REG_SLOT:
                slot = value;
                break;
            case REG_FRAME:
                frame = value;
                break;
            case REG_COMMAND:
                status = runCommand(value, slot, frame);
                break;
            case REG_STATUS:
                // read-only, the write is ignored
                break;
            default:
                throw new IllegalArgumentException(
                        "swap register out of range: " + index);
        }
    }

    /** {@inheritDoc} */
    @Override
    public int tick() {
        return -1;
    }

    /**
     * Loads one slot into one frame, the command path of
     * {@value #COMMAND_PAGE_IN}.
     *
     * @param slot  the swap slot
     * @param frame the physical frame address, page aligned
     * @return {@link #STATUS_OK} or the reason the page was not loaded
     */
    public int pageIn(int slot, int frame) {
        return runCommand(COMMAND_PAGE_IN, slot, frame);
    }

    /**
     * Stores one frame into one slot, the command path of
     * {@value #COMMAND_PAGE_OUT}.
     *
     * @param slot  the swap slot
     * @param frame the physical frame address, page aligned
     * @return {@link #STATUS_OK} or the reason the page was not stored
     */
    public int pageOut(int slot, int frame) {
        return runCommand(COMMAND_PAGE_OUT, slot, frame);
    }

    /**
     * The number of swap slots.
     *
     * @return the number of swap slots
     */
    public int getSlotCount() {
        return slotCount;
    }

    /**
     * The status of the last command.
     *
     * @return the status of the last command
     */
    public int getStatus() {
        return status;
    }

    /**
     * The slot register value.
     *
     * @return the slot register value (snapshot save, task T5.4)
     */
    public int getSlot() {
        return slot;
    }

    /**
     * The frame register value.
     *
     * @return the frame register value (snapshot save, task T5.4)
     */
    public int getFrame() {
        return frame;
    }

    /**
     * A copy of the swap storage.
     *
     * @return a copy of the swap storage: {@code slotCount * PAGE_SIZE}
     *         bytes (snapshot save, task T5.4)
     */
    public byte[] dumpStorage() {
        return storage.clone();
    }

    /**
     * Restores the slot, frame and status registers and the storage
     * image (snapshot restore, task T5.4).
     *
     * @param restoredSlot   the slot register
     * @param restoredFrame  the frame register
     * @param restoredStatus the status register
     * @param image          the storage image, {@code slotCount *
     *                     PAGE_SIZE} bytes
     * @throws IllegalArgumentException if the image has the wrong length
     */
    public void restoreRegisters(int restoredSlot, int restoredFrame,
            int restoredStatus, byte[] image) {
        if (image == null || image.length != storage.length) {
            throw new IllegalArgumentException(
                    "swap storage image must have exactly "
                            + storage.length + " bytes");
        }
        slot = restoredSlot;
        frame = restoredFrame;
        status = restoredStatus;
        System.arraycopy(image, 0, storage, 0, storage.length);
    }

    private int runCommand(int command, int targetSlot, int targetFrame) {
        if (command != COMMAND_PAGE_IN && command != COMMAND_PAGE_OUT) {
            return STATUS_INVALID_COMMAND;
        }
        if (targetSlot < 0 || targetSlot >= slotCount) {
            return STATUS_INVALID_SLOT;
        }
        if (targetFrame < 0 || (targetFrame & (PAGE_SIZE - 1)) != 0) {
            return STATUS_INVALID_FRAME;
        }
        try {
            if (command == COMMAND_PAGE_IN) {
                copySlotToFrame(targetFrame, targetSlot);
            } else {
                copyFrameToSlot(targetFrame, targetSlot);
            }
        } catch (MemoryRangeException | IndexOutOfBoundsException e) {
            // A guest or kernel that names a frame outside the RAM gets
            // the typed status instead of a Java exception.
            return STATUS_INVALID_FRAME;
        }
        return STATUS_OK;
    }

    private void copyFrameToSlot(int targetFrame, int targetSlot) {
        int base = targetSlot * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE; i++) {
            storage[base + i] = (byte) ram.readByte(targetFrame + i);
        }
    }

    private void copySlotToFrame(int targetFrame, int targetSlot) {
        int base = targetSlot * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE; i++) {
            ram.writeByte(targetFrame + i, storage[base + i] & 0xFF);
        }
    }
}