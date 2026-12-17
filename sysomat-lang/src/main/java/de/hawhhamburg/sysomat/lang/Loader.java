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
package de.hawhhamburg.sysomat.lang;

import de.hawhhamburg.sysomat.machine.PhysicalMemory;
import de.hawhhamburg.sysomat.machine.cpu.Edu32Cpu;
import de.hawhhamburg.sysomat.machine.cpu.Registers;
import de.hawhhamburg.sysomat.machine.devices.ConsoleDevice;
import de.hawhhamburg.sysomat.machine.devices.Device;
import de.hawhhamburg.sysomat.machine.devices.DeviceBus;
import de.hawhhamburg.sysomat.machine.devices.DeviceSpace;
import de.hawhhamburg.sysomat.machine.devices.SwapDevice;
import de.hawhhamburg.sysomat.machine.devices.TimerDevice;
import de.hawhhamburg.sysomat.machine.mmu.Mmu;
import de.hawhhamburg.sysomat.machine.mmu.MmuBus;
import java.util.HashMap;
import java.util.Map;

/**
 * The loader of task T4.2 (AGENTS.md section 4.4): it takes a loaded
 * {@link Program} — directly or from a {@link BinaryFormat} image — and
 * builds the machine's address space around it, then establishes the
 * initial state a ring-3 user program starts in.
 *
 * <p>The virtual layout follows AGENTS.md section 4.4:</p>
 * <ul>
 *   <li>the program's segments are mapped at their own virtual
 *       addresses, user-accessible; {@code .text} is read-only, a
 *       writable segment gets the R/W bit;</li>
 *   <li>a user stack grows down from {@link #STACK_TOP_VA};</li>
 *   <li>the physical RAM is direct-mapped at {@link #KERNEL_MAP_VA} for
 *       the kernel (code, stacks, page tables);</li>
 *   <li>the device MMIO pages are mapped at their fixed addresses; only
 *       the console is user-accessible;</li>
 *   <li>an interrupt descriptor table page is mapped user-readable so
 *       ring-3 {@code int} and exception delivery can read the gates
 *       (EDU32 deviation, see {@code docs/ISA.md}).</li>
 * </ul>
 *
 * <p>The initial state sets {@code cr3} and {@code cr0.PG}, the entry
 * {@code eip}, the user {@code esp} and the kernel {@code ksp}, the
 * {@code idtr}, and CPL 3. A placeholder Java handler for the syscall
 * vector {@code 0x80} (DPL 3) records the trap and parks the machine;
 * the real syscall semantics arrive with task T5.2.</p>
 *
 * <p>This class is headless and uses no forbidden API (AGENTS.md
 * section 3.2); it is part of {@code sysomat-lang} and may be compiled
 * with TeaVM later.</p>
 */
public class Loader {

    /** Conventional virtual address of {@code .text} (AGENTS.md 4.4). */
    public static final int TEXT_VA = 0x00400000;
    /** The user stack grows down from this address (AGENTS.md 4.4). */
    public static final int STACK_TOP_VA = 0xBFFFF000;
    /** Base of the kernel direct map of physical RAM (AGENTS.md 4.4). */
    public static final int KERNEL_MAP_VA = 0xC0000000;
    /** The boot-info page lives here (AGENTS.md 4.4); filled by T5.1. */
    public static final int BOOT_INFO_VA = 0xC0001000;
    /** The software-interrupt vector a user program uses for syscalls. */
    public static final int SYSCALL_VECTOR = 0x80;

    private static final int DEFAULT_SWAP_SLOTS = 1024;
    private static final int DEFAULT_STACK_PAGES = 4;
    private static final int DEFAULT_KERNEL_STACK_PAGES = 2;
    /** Physical page zero stays free; loading starts at the next one. */
    private static final int FIRST_FRAME = 0x1000;
    /** The loader needs room for page tables, stacks and the direct map. */
    private static final int MIN_RAM_SIZE = 1024 * 1024;

    private final PhysicalMemory memory;
    private final DeviceSpace deviceSpace;
    private final TimerDevice timer;
    private final ConsoleDevice console;
    private final SwapDevice swap;
    private final Registers registers;
    private final MmuBus mmuBus;
    private final Edu32Cpu cpu;
    private final int ramSize;
    private final int stackPages;
    private final int kernelStackPages;

    private final FrameAllocator allocator =
            new FrameAllocator(FIRST_FRAME, PhysicalMemory.MAX_SIZE);
    private final Map<Integer, Integer> directoryTables = new HashMap<>();

    private int pageDirectory;
    private int idtVirtual = -1;
    private int parkVirtual = -1;
    private int stackTopVirtual = -1;
    private int kernelStackTop = -1;

    private int syscallCount;
    private int lastSyscallNumber;
    private int lastSyscallEip;

    /**
     * Builds a loader with the default RAM size and swap slot count.
     */
    public Loader() {
        this(PhysicalMemory.DEFAULT_SIZE, DEFAULT_SWAP_SLOTS);
    }

    /**
     * @param ramSize the physical RAM size in bytes, within
     *            {@link PhysicalMemory#DEFAULT_SIZE} and
     *            {@link PhysicalMemory#MAX_SIZE}
     */
    public Loader(int ramSize) {
        this(ramSize, DEFAULT_SWAP_SLOTS);
    }

    /**
     * @param ramSize   the physical RAM size in bytes
     * @param swapSlots the number of swap slots of the swap device
     */
    public Loader(int ramSize, int swapSlots) {
        if (ramSize < MIN_RAM_SIZE || ramSize > PhysicalMemory.MAX_SIZE) {
            throw new IllegalArgumentException("unsupported RAM size: " + ramSize);
        }
        this.ramSize = ramSize;
        this.stackPages = DEFAULT_STACK_PAGES;
        this.kernelStackPages = DEFAULT_KERNEL_STACK_PAGES;
        this.memory = new PhysicalMemory(ramSize);
        this.allocator.setLimit(ramSize);
        this.deviceSpace = new DeviceSpace();
        this.timer = new TimerDevice();
        this.console = new ConsoleDevice();
        this.swap = new SwapDevice(swapSlots, memory);
        this.deviceSpace.addDevice(timer);
        this.deviceSpace.addDevice(console);
        this.deviceSpace.addDevice(swap);
        this.registers = new Registers();
        DeviceBus deviceBus = new DeviceBus(memory, deviceSpace);
        this.mmuBus = new MmuBus(deviceBus, registers);
        this.cpu = new Edu32Cpu(mmuBus, deviceSpace, registers);
    }

    /**
     * Loads the program: maps its segments, the stack, the IDT, the park
     * page and the kernel direct map, then sets the initial registers so
     * the CPU starts executing the program in ring 3.
     *
     * @param program the program to load, not {@code null}
     * @throws IllegalArgumentException if the program has no segments or
     *             its entry address is not mapped-able
     */
    public void load(Program program) {
        if (program == null) {
            throw new IllegalArgumentException("program must not be null");
        }
        allocator.reset();
        directoryTables.clear();
        syscallCount = 0;
        lastSyscallNumber = 0;
        lastSyscallEip = 0;

        pageDirectory = allocator.allocate();
        int highestUserEnd = mapSegments(program);
        mapStack();
        idtVirtual = alignUp(highestUserEnd);
        mapIdt();
        parkVirtual = idtVirtual + Mmu.PAGE_SIZE;
        mapPark();
        mapKernelStack();
        mapKernelDirectMap();
        mapDevicePages();
        establishInitialState(program.getEntryAddress());
        registerSyscallHandler();
    }

    /**
     * Loads a {@link BinaryFormat} image and loads the program it
     * carries.
     *
     * @param image the bytes produced by {@link BinaryFormat#write}
     * @throws BinaryFormatException if the image is malformed
     */
    public void loadBinary(byte[] image) {
        load(BinaryFormat.read(image));
    }

    // --- accessors ---------------------------------------------------

    /** @return the simulated CPU */
    public Edu32Cpu getCpu() {
        return cpu;
    }

    /** @return the physical memory behind the machine */
    public PhysicalMemory getMemory() {
        return memory;
    }

    /** @return the live register file */
    public Registers getRegisters() {
        return registers;
    }

    /** @return the device registry */
    public DeviceSpace getDeviceSpace() {
        return deviceSpace;
    }

    /** @return the MMU, for reverse lookups and permission checks */
    public Mmu getMmu() {
        return mmuBus.getMmu();
    }

    /** @return the console device */
    public ConsoleDevice getConsole() {
        return console;
    }

    /** @return the timer device */
    public TimerDevice getTimer() {
        return timer;
    }

    /** @return the swap device */
    public SwapDevice getSwap() {
        return swap;
    }

    /** @return the physical address of the page directory ({@code cr3}) */
    public int getPageDirectory() {
        return pageDirectory;
    }

    /** @return the virtual address of the IDT, or -1 before loading */
    public int getIdtVirtual() {
        return idtVirtual;
    }

    /** @return the virtual address of the syscall park loop */
    public int getParkVirtual() {
        return parkVirtual;
    }

    /** @return the virtual address the user stack top ({@code esp}) starts at */
    public int getStackTopVirtual() {
        return stackTopVirtual;
    }

    /** @return the virtual address of the kernel stack top ({@code ksp}) */
    public int getKernelStackTop() {
        return kernelStackTop;
    }

    /** @return how often the syscall vector trapped since the last load */
    public int getSyscallCount() {
        return syscallCount;
    }

    /** @return {@code eax} at the last syscall trap (the syscall number) */
    public int getLastSyscallNumber() {
        return lastSyscallNumber;
    }

    /** @return the user {@code eip} at the last syscall trap */
    public int getLastSyscallEip() {
        return lastSyscallEip;
    }

    // --- address space construction ----------------------------------

    /**
     * Maps every segment of the program at its own virtual address and
     * copies its data into fresh physical frames.
     *
     * @return the highest page-aligned virtual address the segments reach
     */
    private int mapSegments(Program program) {
        if (program.getSegments().isEmpty()) {
            throw new IllegalArgumentException("program has no segments");
        }
        int highest = 0;
        for (Segment segment : program.getSegments()) {
            int end = mapSegment(segment);
            if (end > highest) {
                highest = end;
            }
        }
        return highest;
    }

    private int mapSegment(Segment segment) {
        int virtual = segment.getVirtualAddress();
        int size = segment.getSize();
        byte[] data = segment.getData();
        int pageStart = virtual & ~Mmu.OFFSET_MASK;
        int offsetInPage = virtual & Mmu.OFFSET_MASK;
        int pages = (offsetInPage + size + Mmu.PAGE_SIZE - 1) / Mmu.PAGE_SIZE;
        if (pages == 0) {
            pages = 1;
        }
        int frameBase = allocator.allocatePages(pages);
        for (int i = 0; i < size; i++) {
            memory.writeByte(frameBase + offsetInPage + i, data[i] & 0xFF);
        }
        int permissions = Mmu.ENTRY_PRESENT | Mmu.ENTRY_US;
        if ((segment.getFlags() & Segment.FLAG_WRITABLE) != 0) {
            permissions |= Mmu.ENTRY_RW;
        }
        for (int page = 0; page < pages; page++) {
            mapPage(pageStart + page * Mmu.PAGE_SIZE,
                    frameBase + page * Mmu.PAGE_SIZE, permissions);
        }
        return pageStart + pages * Mmu.PAGE_SIZE;
    }

    private void mapStack() {
        int frameBase = allocator.allocatePages(stackPages);
        int permissions = Mmu.ENTRY_PRESENT | Mmu.ENTRY_RW | Mmu.ENTRY_US;
        for (int page = 0; page < stackPages; page++) {
            mapPage(STACK_TOP_VA - (page + 1) * Mmu.PAGE_SIZE,
                    frameBase + page * Mmu.PAGE_SIZE, permissions);
        }
        stackTopVirtual = STACK_TOP_VA;
    }

    private void mapIdt() {
        int frame = allocator.allocate();
        for (int i = 0; i < Mmu.PAGE_SIZE; i++) {
            memory.writeByte(frame + i, 0);
        }
        // User-readable so ring 3 can read gate entries; ring 0 ignores
        // the R/W bit and may still write the table.
        mapPage(idtVirtual, frame, Mmu.ENTRY_PRESENT | Mmu.ENTRY_US);
    }

    private void mapPark() {
        int frame = allocator.allocate();
        writeSelfJump(frame);
        mapPage(parkVirtual, frame, Mmu.ENTRY_PRESENT | Mmu.ENTRY_US);
    }

    private void mapKernelStack() {
        int frameBase = allocator.allocatePages(kernelStackPages);
        kernelStackTop = KERNEL_MAP_VA + frameBase + kernelStackPages * Mmu.PAGE_SIZE;
    }

    /**
     * Direct-maps the whole physical RAM at {@link #KERNEL_MAP_VA}
     * (AGENTS.md 4.4): kernel pages, no user access.
     */
    private void mapKernelDirectMap() {
        int permissions = Mmu.ENTRY_PRESENT | Mmu.ENTRY_RW;
        for (int physical = 0; physical < ramSize; physical += Mmu.PAGE_SIZE) {
            mapPage(KERNEL_MAP_VA + physical, physical, permissions);
        }
    }

    /**
     * Maps the device MMIO pages at their fixed addresses. The console
     * is user-accessible; timer and swap are kernel-only (AGENTS.md
     * 4.5: ring-3 code reaches only the console, by MMIO).
     */
    private void mapDevicePages() {
        mapMmioPage(timer, Mmu.ENTRY_PRESENT);
        mapMmioPage(console, Mmu.ENTRY_PRESENT | Mmu.ENTRY_RW | Mmu.ENTRY_US);
        mapMmioPage(swap, Mmu.ENTRY_PRESENT);
    }

    private void mapMmioPage(Device device, int permissions) {
        int base = device.getMmioBase() & ~Mmu.OFFSET_MASK;
        mapPage(base, device.getMmioBase(), permissions);
    }

    private void establishInitialState(int entry) {
        registers.setCr3(pageDirectory);
        registers.setCr0(Registers.CR0_PG);
        registers.setEip(entry);
        registers.setEsp(stackTopVirtual);
        registers.setKsp(kernelStackTop);
        registers.setIdtr(idtVirtual);
        registers.setEflags(0);
        registers.setCpl(3);
    }

    /**
     * Registers the placeholder syscall handler: it records the trap and
     * parks the machine so a bounded {@code run} reaches a quiet state.
     * Task T5.2 replaces it with the real syscall dispatch.
     */
    private void registerSyscallHandler() {
        cpu.registerInterruptHandler(SYSCALL_VECTOR, 3, (vector, frame, regs) -> {
            syscallCount++;
            lastSyscallNumber = regs.getEax();
            lastSyscallEip = frame.getEip();
            frame.setEip(parkVirtual);
        });
    }

    // --- page table helpers ------------------------------------------

    /**
     * Returns the physical page table for the directory entry of
     * {@code virtualBase}, allocating and linking it on first use.
     */
    private int tableFor(int virtualBase) {
        int directoryIndex = (virtualBase >>> 22) & 0x3FF;
        Integer table = directoryTables.get(directoryIndex);
        if (table == null) {
            table = allocator.allocate();
            for (int i = 0; i < Mmu.PAGE_SIZE / 4; i++) {
                memory.writeWord(table + i * 4, 0);
            }
            directoryTables.put(directoryIndex, table);
            memory.writeWord(pageDirectory + directoryIndex * 4,
                    table | Mmu.ENTRY_PRESENT);
        }
        return table;
    }

    private void mapPage(int virtualBase, int physicalBase, int permissions) {
        int table = tableFor(virtualBase);
        int leafIndex = (virtualBase >>> 12) & 0x3FF;
        memory.writeWord(table + leafIndex * 4,
                (physicalBase & Mmu.FRAME_MASK) | permissions);
    }

    /**
     * Writes a 16-byte {@code jmp self} instruction: the syscall handler
     * parks the machine here after the trap.
     */
    private void writeSelfJump(int physicalAddress) {
        memory.writeByte(physicalAddress, 0x30);       // opcode JMP
        memory.writeByte(physicalAddress + 1, 0x00);   // reg 0, mode REG
        memory.writeByte(physicalAddress + 2, 0x00);   // base 0, index 0
        memory.writeByte(physicalAddress + 3, 0x10);   // IMM flag
        memory.writeWord(physicalAddress + 4, 0);      // disp 0
        memory.writeWord(physicalAddress + 8, -16);    // imm: back to self
        memory.writeWord(physicalAddress + 12, 0);
    }

    private static int alignUp(int value) {
        return (value + Mmu.PAGE_SIZE - 1) & ~Mmu.OFFSET_MASK;
    }

    /** A simple bump allocator over physical frames. */
    private static final class FrameAllocator {
        private int limit;
        private int next;

        FrameAllocator(int start, int limit) {
            this.next = start;
            this.limit = limit;
        }

        void setLimit(int limit) {
            this.limit = limit;
        }

        void reset() {
            next = FIRST_FRAME;
        }

        int allocate() {
            if (next + Mmu.PAGE_SIZE > limit) {
                throw new IllegalStateException("out of physical memory");
            }
            int frame = next;
            next += Mmu.PAGE_SIZE;
            return frame;
        }

        int allocatePages(int count) {
            int base = next;
            for (int i = 0; i < count; i++) {
                allocate();
            }
            return base;
        }
    }
}