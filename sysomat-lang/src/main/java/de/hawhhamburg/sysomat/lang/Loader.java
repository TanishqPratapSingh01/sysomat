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

import de.hawhhamburg.sysomat.kernel.Kernel;
import de.hawhhamburg.sysomat.kernel.Process;
import de.hawhhamburg.sysomat.kernel.ProcessContext;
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
import de.hawhhamburg.sysomat.scheduler.RoundRobinScheduler;
import java.util.HashMap;
import java.util.Map;

/**
 * The loader of task T4.2 (AGENTS.md section 4.4): it takes loaded
 * {@link Program}s — directly or from {@link BinaryFormat} images —
 * and builds the machine around them. {@link #load(Program)} boots the
 * machine with the first program; {@link #createProcess(Program)} adds
 * further processes (task T5.1), each with its own page directory and
 * kernel stack, registered in the {@link Kernel} process table.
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
 *   <li>the IDT ({@link #IDT_VA}) and the syscall park loop
 *       ({@link #PARK_VA}) live at fixed addresses below the
 *       conventional {@code .text} and share one physical frame each
 *       across all processes;</li>
 *   <li>the boot-info page sits at physical {@link
 *       de.hawhhamburg.sysomat.kernel.BootInfo#FRAME}.</li>
 * </ul>
 *
 * <p>The kernel direct map and the MMIO mappings are machine-wide: one
 * set of shared page tables, linked into every process directory. The
 * initial state sets {@code cr0.PG}, the {@code idtr} and CPL 3; the
 * per-process {@code cr3}, {@code eip}, {@code esp}, {@code ksp} and
 * {@code eflags} come from the process context via the kernel's first
 * dispatch. The kernel's Java handlers are registered on the CPU: the
 * syscall vector {@code 0x80} (DPL 3) with the syscalls of AGENTS.md
 * section 4.6, the timer vector 32 and the fault vectors {0, 6, 13, 14}
 * (DPL 0).</p>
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
    /** The boot-info page lives here (AGENTS.md 4.4). */
    public static final int BOOT_INFO_VA = 0xC0001000;
    /** The software-interrupt vector a user program uses for syscalls. */
    public static final int SYSCALL_VECTOR = 0x80;
    /** Fixed virtual address of the shared IDT page. */
    public static final int IDT_VA = 0x003FE000;
    /** Fixed virtual address of the shared syscall park loop. */
    public static final int PARK_VA = 0x003FF000;

    private static final int DEFAULT_SWAP_SLOTS = 1024;
    private static final int DEFAULT_STACK_PAGES = 4;
    private static final int DEFAULT_KERNEL_STACK_PAGES = 2;
    /**
     * Physical page zero stays free and page one is the boot-info page;
     * loading starts at the next one.
     */
    private static final int FIRST_FRAME = 0x2000;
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
    private final Kernel kernel;
    private final int ramSize;
    private final int stackPages;
    private final int kernelStackPages;

    private final FrameAllocator allocator =
            new FrameAllocator(FIRST_FRAME, PhysicalMemory.MAX_SIZE);
    /** Machine-wide page tables: kernel direct map and MMIO pages. */
    private final Map<Integer, Integer> sharedTables = new HashMap<>();
    /** The directory the tables are being built for right now. */
    private Map<Integer, Integer> buildingTables;
    private int buildingDirectory = -1;

    private int idtFrame = -1;
    private int parkFrame = -1;
    private boolean kernelHandlersRegistered;

    /**
     * Builds a loader with the default RAM size, swap slot count and
     * process limit.
     */
    public Loader() {
        this(PhysicalMemory.DEFAULT_SIZE, DEFAULT_SWAP_SLOTS,
                de.hawhhamburg.sysomat.kernel.BootInfo.DEFAULT_MAX_PROCESSES);
    }

    /**
     * @param ramSize the physical RAM size in bytes, at least 1 MiB and
     *            at most {@link PhysicalMemory#MAX_SIZE}
     */
    public Loader(int ramSize) {
        this(ramSize, DEFAULT_SWAP_SLOTS,
                de.hawhhamburg.sysomat.kernel.BootInfo.DEFAULT_MAX_PROCESSES);
    }

    /**
     * @param ramSize   the physical RAM size in bytes
     * @param swapSlots the number of swap slots of the swap device
     */
    public Loader(int ramSize, int swapSlots) {
        this(ramSize, swapSlots,
                de.hawhhamburg.sysomat.kernel.BootInfo.DEFAULT_MAX_PROCESSES);
    }

    /**
     * @param ramSize      the physical RAM size in bytes
     * @param swapSlots    the number of swap slots of the swap device
     * @param maxProcesses the maximum number of processes, within
     *                   {@link de.hawhhamburg.sysomat.kernel.BootInfo#MAX_PROCESS_LIMIT}
     */
    public Loader(int ramSize, int swapSlots, int maxProcesses) {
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
        this.kernel = new Kernel(registers, memory, mmuBus.getMmu(),
                cpu, console, new RoundRobinScheduler(),
                FIRST_FRAME, ramSize - FIRST_FRAME,
                swapSlots, maxProcesses);
    }

    /**
     * Boots the machine with the program: builds the shared machine
     * mappings, creates the process and dispatches it, so the CPU
     * starts executing the program in ring 3. Loading again rebuilds
     * the whole machine; process identifiers start over at 1.
     *
     * @param program the program to load, not {@code null}
     * @return the first process, in state {@link
     *         de.hawhhamburg.sysomat.kernel.ProcessState#RUNNING}
     * @throws IllegalArgumentException if the program has no segments or
     *             its entry address is not mapped-able
     */
    public Process load(Program program) {
        if (program == null) {
            throw new IllegalArgumentException("program must not be null");
        }
        allocator.reset();
        sharedTables.clear();
        kernel.reset();

        buildSharedMappings();
        Process first = createProcess(program);
        establishSystemState();
        kernel.switchTo(first);
        registerKernelHandlers();
        return first;
    }

    /**
     * Loads a {@link BinaryFormat} image and boots the machine with the
     * program it carries.
     *
     * @param image the bytes produced by {@link BinaryFormat#write}
     * @return the first process
     * @throws BinaryFormatException if the image is malformed
     */
    public Process loadBinary(byte[] image) {
        return load(BinaryFormat.read(image));
    }

    /**
     * Adds a process for the program (task T5.1): a fresh page
     * directory with the segments, the stack, the shared IDT and park
     * pages mapped, plus a private kernel stack. The process starts in
     * state {@link de.hawhhamburg.sysomat.kernel.ProcessState#READY};
     * the kernel dispatches it like any other process.
     *
     * @param program the program to load, not {@code null}
     * @return the new process
     * @throws IllegalStateException when the process table is full
     */
    public Process createProcess(Program program) {
        if (program == null) {
            throw new IllegalArgumentException("program must not be null");
        }
        buildingTables = new HashMap<>();
        buildingDirectory = allocator.allocate();
        for (int i = 0; i < Mmu.PAGE_SIZE / 4; i++) {
            memory.writeWord(buildingDirectory + i * 4, 0);
        }
        // Link the machine-wide tables: kernel direct map and MMIO.
        for (Map.Entry<Integer, Integer> entry : sharedTables.entrySet()) {
            memory.writeWord(buildingDirectory + entry.getKey() * 4,
                    entry.getValue() | Mmu.ENTRY_PRESENT);
        }
        mapSegments(program);
        mapStack();
        mapIdt();
        mapPark();

        ProcessContext context = new ProcessContext();
        context.setEip(program.getEntryAddress());
        context.setEsp(STACK_TOP_VA);
        context.setCr3(buildingDirectory);
        context.setKsp(mapKernelStack());

        Process process = kernel.addProcess(context);
        buildingTables = null;
        buildingDirectory = -1;
        return process;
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

    /** @return the kernel: process table, context switch, boot info */
    public Kernel getKernel() {
        return kernel;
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

    /** @return the virtual address of the IDT */
    public int getIdtVirtual() {
        return IDT_VA;
    }

    /** @return the virtual address of the syscall park loop */
    public int getParkVirtual() {
        return PARK_VA;
    }

    /** @return the virtual address the user stack top ({@code esp}) starts at */
    public int getStackTopVirtual() {
        return STACK_TOP_VA;
    }

    // --- snapshot support (task T5.4) ----------------------------------

    /** @return the physical frame of the shared IDT page */
    public int getIdtFrame() {
        return idtFrame;
    }

    /** @return the physical frame of the shared park page */
    public int getParkFrame() {
        return parkFrame;
    }

    /** @return the physical RAM size in bytes */
    public int getRamSize() {
        return ramSize;
    }

    /**
     * Restores the shared IDT and park page frames (snapshot restore).
     *
     * @param restoredIdtFrame  the IDT page frame
     * @param restoredParkFrame the park page frame
     */
    public void restoreSharedPages(int restoredIdtFrame, int restoredParkFrame) {
        idtFrame = restoredIdtFrame;
        parkFrame = restoredParkFrame;
    }

    /** @return the frame pool cursor of the loader */
    public int getAllocatorNext() {
        return allocator.getNext();
    }

    /**
     * Restores the frame pool cursor (snapshot restore).
     *
     * @param next the physical address the pool continues at
     */
    public void restoreAllocatorNext(int next) {
        allocator.setNext(next);
    }

    /** @return a copy of the machine-wide table links (directory index to table) */
    public Map<Integer, Integer> getSharedTablesCopy() {
        return new HashMap<>(sharedTables);
    }

    /**
     * Replaces the machine-wide table links (snapshot restore).
     *
     * @param tables the directory index to physical table map
     */
    public void restoreSharedTables(Map<Integer, Integer> tables) {
        sharedTables.clear();
        if (tables != null) {
            sharedTables.putAll(tables);
        }
    }

    // --- shared machine mappings --------------------------------------

    /**
     * Builds the machine-wide mappings once: the kernel direct map of
     * the whole RAM, the MMIO pages and the shared IDT and park frames.
     * The tables land in {@link #sharedTables} and are linked into
     * every process directory.
     */
    private void buildSharedMappings() {
        buildingTables = sharedTables;
        buildingDirectory = -1;
        mapKernelDirectMap();
        mapDevicePages();
        idtFrame = allocator.allocate();
        for (int i = 0; i < Mmu.PAGE_SIZE; i++) {
            memory.writeByte(idtFrame + i, 0);
        }
        parkFrame = allocator.allocate();
        writeSelfJump(parkFrame);
        buildingTables = null;
        buildingDirectory = -1;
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

    // --- per-process address space ------------------------------------

    /**
     * Maps every segment of the program at its own virtual address and
     * copies its data into fresh physical frames.
     */
    private void mapSegments(Program program) {
        if (program.getSegments().isEmpty()) {
            throw new IllegalArgumentException("program has no segments");
        }
        for (Segment segment : program.getSegments()) {
            mapSegment(segment);
        }
    }

    private void mapSegment(Segment segment) {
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
    }

    private void mapStack() {
        int frameBase = allocator.allocatePages(stackPages);
        int permissions = Mmu.ENTRY_PRESENT | Mmu.ENTRY_RW | Mmu.ENTRY_US;
        for (int page = 0; page < stackPages; page++) {
            mapPage(STACK_TOP_VA - (page + 1) * Mmu.PAGE_SIZE,
                    frameBase + page * Mmu.PAGE_SIZE, permissions);
        }
    }

    /** Maps the shared IDT frame into the directory at {@link #IDT_VA}. */
    private void mapIdt() {
        // User-readable so ring 3 can read gate entries; ring 0 ignores
        // the R/W bit and may still write the table.
        mapPage(IDT_VA, idtFrame, Mmu.ENTRY_PRESENT | Mmu.ENTRY_US);
    }

    /** Maps the shared park frame into the directory at {@link #PARK_VA}. */
    private void mapPark() {
        mapPage(PARK_VA, parkFrame, Mmu.ENTRY_PRESENT | Mmu.ENTRY_US);
    }

    /**
     * Allocates the process's private kernel stack in the direct map.
     *
     * @return the virtual address of the stack top, the initial
     *         {@code ksp} value
     */
    private int mapKernelStack() {
        int frameBase = allocator.allocatePages(kernelStackPages);
        return KERNEL_MAP_VA + frameBase + kernelStackPages * Mmu.PAGE_SIZE;
    }

    private void establishSystemState() {
        registers.setCr0(Registers.CR0_PG);
        registers.setIdtr(IDT_VA);
        registers.setEflags(0);
        registers.setCpl(3);
    }

    /**
     * Registers the Java kernel handlers on the CPU: the syscall vector
     * {@code 0x80} (DPL 3, reachable from user code), the timer vector
     * 32 and the fault vectors {0, 6, 13, 14} (DPL 0 — only the machine
     * delivers them). A faulty ring-3 process ends with a visible cause;
     * the machine keeps running (AGENTS.md sections 4.3 and 4.6).
     * Package-private: the snapshot restore of task T5.4 re-attaches
     * the handlers to a fresh CPU.
     */
    void registerKernelHandlers() {
        if (kernelHandlersRegistered) {
            return;
        }
        kernelHandlersRegistered = true;
        cpu.registerInterruptHandler(SYSCALL_VECTOR, 3, kernel.createSyscallHandler());
        cpu.registerInterruptHandler(TimerDevice.INTERRUPT_VECTOR, 0,
                kernel.createTimerHandler());
        for (int vector : Kernel.FAULT_VECTORS) {
            cpu.registerInterruptHandler(vector, 0, kernel.createFaultHandler());
        }
    }

    // --- page table helpers ------------------------------------------

    /**
     * Returns the physical page table for the directory entry of
     * {@code virtualBase}, allocating and linking it on first use.
     * Machine-wide indices (kernel direct map, MMIO) resolve to the
     * shared tables and are not relinked.
     */
    private int tableFor(int virtualBase) {
        int directoryIndex = (virtualBase >>> 22) & 0x3FF;
        Integer table = buildingTables.get(directoryIndex);
        if (table == null && buildingTables != sharedTables) {
            table = sharedTables.get(directoryIndex);
        }
        if (table == null) {
            table = allocator.allocate();
            for (int i = 0; i < Mmu.PAGE_SIZE / 4; i++) {
                memory.writeWord(table + i * 4, 0);
            }
            buildingTables.put(directoryIndex, table);
            if (buildingDirectory >= 0) {
                memory.writeWord(buildingDirectory + directoryIndex * 4,
                        table | Mmu.ENTRY_PRESENT);
            }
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

        int getNext() {
            return next;
        }

        void setNext(int value) {
            next = value;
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