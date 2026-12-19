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

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.border.TitledBorder;

import pub.source.sysomat.kernel.ProcessState;
import pub.source.sysomat.machine.cpu.CpuState;

/**
 * Read-only start page of GUI phase 1. The panel displays consistent
 * snapshots from {@link SystemOverviewModel}; it never changes the machine.
 * Its buttons only ask the containing {@link MachineViews} to select an
 * existing detail tab, leaving the central execution controls untouched.
 */
public final class SystemOverviewPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final Font MONO =
            new Font(Font.MONOSPACED, Font.PLAIN, 12);

    /** Destinations of the detail links offered by the overview cards. */
    public enum Detail {
        /** Register and flags tab. */
        CPU,
        /** Memory laboratory tab. */
        MEMORY,
        /** Process tree in the memory laboratory tab. */
        PROCESSES,
        /** Live page-fault statistics tab. */
        OPERATING_SYSTEM,
        /** Hexdump tab for the device/MMIO addresses. */
        DEVICES
    }

    /** Application model supplying the current messages. */
    private final AppModel appModel;
    /** Headless model supplying the overview snapshots. */
    private final SystemOverviewModel overviewModel;
    /** Cards whose titles and buttons are retexted on language changes. */
    private final List<Card> cards = new ArrayList<>();
    /** Heading of the overview start page. */
    private final JLabel heading = new JLabel();
    /** Hint explaining that this page does not change the machine. */
    private final JLabel hint = new JLabel();
    /** Card showing CPU state and registers. */
    private Card cpuCard;
    /** Card showing RAM, TLB, frame pool and swap geometry. */
    private Card memoryCard;
    /** Card showing the process table. */
    private Card processesCard;
    /** Card showing kernel, scheduler and page-fault components. */
    private Card operatingSystemCard;
    /** Card showing timer, console and swap device state. */
    private Card devicesCard;
    /** Recipient of detail-link requests. */
    private Consumer<Detail> detailHandler = detail -> { };

    /**
     * Creates the overview panel.
     *
     * @param appModel supplies the current messages, not {@code null}
     * @param overviewModel supplies immutable machine snapshots, not {@code null}
     */
    public SystemOverviewPanel(AppModel appModel,
            SystemOverviewModel overviewModel) {
        if (appModel == null || overviewModel == null) {
            throw new IllegalArgumentException("models must not be null");
        }
        this.appModel = appModel;
        this.overviewModel = overviewModel;
        setLayout(new BorderLayout(8, 8));
        buildContent();
        applyTexts();
        refresh();
    }

    /**
     * Sets the recipient of detail-link requests.
     *
     * @param handler receives the requested destination, not {@code null}
     */
    public void setDetailHandler(Consumer<Detail> handler) {
        if (handler == null) {
            throw new IllegalArgumentException("handler must not be null");
        }
        detailHandler = handler;
    }

    /** Re-reads all visible strings from the current message bundle. */
    public void applyTexts() {
        heading.setText(messages().get("overview.heading"));
        hint.setText(messages().get("overview.readOnlyHint"));
        for (Card card : cards) {
            ((TitledBorder) card.panel.getBorder()).setTitle(
                    messages().get(card.titleKey));
            card.button.setText(messages().get(card.buttonKey));
        }
        render();
    }

    /** Publishes the latest model snapshot without reading the machine. */
    public void refresh() {
        render();
    }

    private Messages messages() {
        return appModel.getMessages();
    }

    private void buildContent() {
        JPanel header = new JPanel(new GridLayout(0, 1));
        header.add(heading);
        header.add(hint);
        add(header, BorderLayout.NORTH);

        cpuCard = new Card("overview.card.cpu",
                "overview.detail.cpu", Detail.CPU, 6);
        memoryCard = new Card("overview.card.memory",
                "overview.detail.memory", Detail.MEMORY, 5);
        processesCard = new Card("overview.card.processes",
                "overview.detail.processes", Detail.PROCESSES, 8);
        operatingSystemCard = new Card("overview.card.os",
                "overview.detail.os", Detail.OPERATING_SYSTEM, 5);
        devicesCard = new Card("overview.card.devices",
                "overview.detail.devices", Detail.DEVICES, 4);

        JPanel grid = new JPanel(new GridBagLayout());
        grid.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        addCard(grid, cpuCard, 0, 0, 1);
        addCard(grid, memoryCard, 1, 0, 1);
        addCard(grid, processesCard, 0, 1, 2);
        addCard(grid, operatingSystemCard, 0, 2, 1);
        addCard(grid, devicesCard, 1, 2, 1);
        JScrollPane scroll = new JScrollPane(grid);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll, BorderLayout.CENTER);
    }

    private static void addCard(JPanel grid, Card card, int x, int y,
            int width) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = x;
        constraints.gridy = y;
        constraints.gridwidth = width;
        constraints.weightx = 1.0;
        constraints.weighty = 1.0;
        constraints.fill = GridBagConstraints.BOTH;
        constraints.insets = new Insets(5, 5, 5, 5);
        grid.add(card.panel, constraints);
    }

    private void render() {
        SystemOverviewModel.Snapshot snapshot = overviewModel.getSnapshot();
        renderCpu(snapshot);
        renderMemory(snapshot);
        renderProcesses(snapshot);
        renderOperatingSystem(snapshot);
        renderDevices(snapshot);
    }

    private void renderCpu(SystemOverviewModel.Snapshot snapshot) {
        cpuCard.text.setText(String.join("\n",
                messages().get("overview.cpu.state",
                        cpuState(snapshot.getCpuState())),
                messages().get("overview.cpu.time",
                        snapshot.getLogicalTime()),
                messages().get("overview.cpu.cpl", snapshot.getCpl()),
                messages().get("overview.cpu.eip", hex(snapshot.getEip())),
                messages().get("overview.cpu.cr3", hex(snapshot.getCr3())),
                messages().get("overview.cpu.paging",
                        enabled(snapshot.isPagingEnabled()))));
    }

    private void renderMemory(SystemOverviewModel.Snapshot snapshot) {
        String pool = snapshot.getFramePoolCapacity() == 0
                ? messages().get("overview.memory.pool.unavailable")
                : messages().get("overview.memory.pool",
                        snapshot.getFramePoolFree(),
                        snapshot.getFramePoolCapacity());
        memoryCard.text.setText(String.join("\n",
                messages().get("overview.memory.ram", snapshot.getRamSize(),
                        snapshot.getRamSize() / (1024 * 1024)),
                messages().get("overview.memory.tlb",
                        snapshot.getTlbCapacity(), snapshot.getTlbHits(),
                        snapshot.getTlbMisses()),
                pool,
                messages().get("overview.memory.swap",
                        snapshot.getSwapSlots())));
    }

    private void renderProcesses(SystemOverviewModel.Snapshot snapshot) {
        List<SystemOverviewModel.ProcessSnapshot> processes =
                snapshot.getProcesses();
        StringBuilder text = new StringBuilder(messages().get(
                "overview.processes.count", processes.size(),
                snapshot.getMaxProcesses()));
        if (processes.isEmpty()) {
            text.append('\n').append(messages().get("overview.processes.none"));
        } else {
            for (SystemOverviewModel.ProcessSnapshot process : processes) {
                text.append('\n').append(messages().get(
                        "overview.process.row", process.getPid(),
                        processState(process.getState()), hex(process.getEip()),
                        hex(process.getCr3())));
                if (process.getState() == ProcessState.BLOCKED) {
                    text.append('\n').append(messages().get(
                            "overview.process.sleep", process.getSleepTicks()));
                } else if (process.getState() == ProcessState.TERMINATED) {
                    text.append('\n').append(messages().get(
                            "overview.process.exit", process.getExitCode(),
                            process.getFaultVector()));
                }
            }
        }
        processesCard.text.setText(text.toString());
    }

    private void renderOperatingSystem(
            SystemOverviewModel.Snapshot snapshot) {
        String kernel = snapshot.getRunningPid() < 0
                ? messages().get("overview.os.kernel.idle")
                : messages().get("overview.os.kernel.running",
                        snapshot.getRunningPid());
        operatingSystemCard.text.setText(String.join("\n",
                kernel,
                messages().get("overview.os.scheduler",
                        scheduler(snapshot.getSchedulerName())),
                messages().get("overview.os.pageFault",
                        pageFaultHandler(snapshot.getPageFaultHandlerName())),
                messages().get("overview.os.pageFault.count",
                        snapshot.getPageFaultCount())));
    }

    private void renderDevices(SystemOverviewModel.Snapshot snapshot) {
        devicesCard.text.setText(String.join("\n",
                messages().get("overview.device.timer",
                        enabled(snapshot.isTimerEnabled()),
                        snapshot.getTimerReload()),
                messages().get("overview.device.console",
                        snapshot.getConsoleOutputCount()),
                messages().get("overview.device.swap",
                        snapshot.getSwapStatus())));
    }

    private String cpuState(CpuState state) {
        return messages().get("overview.state."
                + state.name().toLowerCase(Locale.ROOT));
    }

    private String processState(ProcessState state) {
        return messages().get("memory.process.state."
                + state.name().toLowerCase(Locale.ROOT));
    }

    private String enabled(boolean value) {
        return messages().get(value
                ? "overview.enabled" : "overview.disabled");
    }

    private String scheduler(String technicalName) {
        if ("RoundRobinScheduler".equals(technicalName)) {
            return messages().get("overview.scheduler.roundRobin");
        }
        if ("GuestScheduler".equals(technicalName)) {
            return messages().get("overview.scheduler.guest");
        }
        return technicalName;
    }

    private String pageFaultHandler(String technicalName) {
        if (technicalName.isEmpty()) {
            return messages().get("overview.os.notConfigured");
        }
        if ("PageFaultHandler".equals(technicalName)) {
            return messages().get("overview.os.pageFault.java");
        }
        return technicalName;
    }

    private static String hex(int value) {
        return String.format(Locale.ROOT, "0x%08X", value);
    }

    /** One titled, read-only card with a detail-link button. */
    private final class Card {

        private final JPanel panel;
        private final JTextArea text;
        private final JButton button;
        private final String titleKey;
        private final String buttonKey;

        private Card(String titleKey, String buttonKey, Detail detail,
                int rows) {
            this.titleKey = titleKey;
            this.buttonKey = buttonKey;
            panel = new JPanel(new BorderLayout(4, 4));
            panel.setBorder(BorderFactory.createTitledBorder(""));
            text = new JTextArea(rows, 36);
            text.setEditable(false);
            text.setFocusable(false);
            text.setLineWrap(false);
            text.setFont(MONO);
            JScrollPane scroll = new JScrollPane(text);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            panel.add(scroll, BorderLayout.CENTER);
            button = new JButton();
            button.addActionListener(event -> detailHandler.accept(detail));
            panel.add(button, BorderLayout.SOUTH);
            cards.add(this);
        }
    }
}
