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
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import javax.swing.AbstractListModel;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.ListModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.table.AbstractTableModel;

import pub.source.sysomat.lang.Loader;
import pub.source.sysomat.machine.cpu.Decoder;
import pub.source.sysomat.machine.cpu.RegisterId;

/**
 * The machine views of tasks T7.2, T7.3, T8.1, T8.2 and T8.3: a tabbed
 * panel with the register and flags table, a virtualised hexdump, the
 * disassembly with the running instruction and breakpoints marked, the
 * stack, the page-table/TLB memory laboratory, and live page-fault
 * statistics.
 *
 * <p>Machine reads are confined to {@link #refresh()}, which the main
 * window calls under the controller's read lock after construction and
 * during session rebinding. Swing models serve the resulting immutable
 * row snapshots, so painting never reads registers, page tables or memory
 * concurrently with a run batch.
 * Unchanged snapshots fire no list/table events. Clicked disassembly
 * rows toggle breakpoints through the registered handler.</p>
 */
public final class MachineViews extends JPanel {

    private static final long serialVersionUID = 1L;

    /** Rows of the hexdump shown by default (one 4 KiB page plus slack). */
    static final int DEFAULT_HEX_ROWS = 512;
    /** Instruction slots of the disassembly shown by default. */
    static final int DEFAULT_DISASM_COUNT = 24;
    /** Dwords of the stack shown by default. */
    static final int DEFAULT_STACK_ENTRIES = 16;

    private static final RegisterId[] REGISTERS = {
            RegisterId.EAX, RegisterId.EBX, RegisterId.ECX, RegisterId.EDX,
            RegisterId.EBP, RegisterId.ESP, RegisterId.EIP,
            RegisterId.EFLAGS, RegisterId.CR0, RegisterId.CR2,
            RegisterId.CR3, RegisterId.IDTR, RegisterId.KSP,
            RegisterId.CPL};

    private static final Font MONO =
            new Font(Font.MONOSPACED, Font.PLAIN, 12);

    private final AppModel model;
    private IntConsumer breakpointHandler = address -> { };

    private CpuView cpu;
    private HexdumpModel hexdump;
    private DisassemblyModel disasm;
    private StackModel stack;
    private MemoryLabModel memoryLab;
    private MemoryLabPanel memoryPanel;
    private MemoryLabPanel.ActionHandler memoryLabActionHandler;
    private PageFaultStatsModel pageFaultModel;
    private PageFaultPanel pageFaultPanel;

    private JTabbedPane tabs;
    private JTable registerTable;
    private RegisterTableModel registerModel;
    private RowListModel hexModel;
    private RowListModel disasmModel;
    private RowListModel stackModel;
    private JList<String> hexList;
    private JList<String> disasmList;
    private JList<String> stackList;
    private JLabel flagsLabel;
    private final JCheckBox cfBox = new JCheckBox("CF");
    private final JCheckBox zfBox = new JCheckBox("ZF");
    private final JCheckBox sfBox = new JCheckBox("SF");
    private final JCheckBox ifBox = new JCheckBox("IF");
    private final JCheckBox ofBox = new JCheckBox("OF");
    private final JCheckBox pgBox = new JCheckBox("PG");

    /**
     * @param model the application model supplying the machine and the
     *        messages, not {@code null}
     */
    public MachineViews(AppModel model) {
        this.model = model;
        setLayout(new BorderLayout());
        createModels(model.getLoader());
        buildTabs();
        applyTexts();
        refresh();
    }

    /**
     * Sets the action invoked when a disassembly row is clicked.
     *
     * @param handler receives the instruction address, not {@code null}
     */
    public void setBreakpointHandler(IntConsumer handler) {
        if (handler == null) {
            throw new IllegalArgumentException("handler must not be null");
        }
        breakpointHandler = handler;
    }

    /**
     * Sets the locked machine mutations used by the memory laboratory.
     *
     * @param handler the edit/flush handler, or {@code null} for read-only
     */
    void setMemoryLabActionHandler(MemoryLabPanel.ActionHandler handler) {
        memoryLabActionHandler = handler;
        if (memoryPanel != null) {
            memoryPanel.setActionHandler(handler);
        }
        if (pageFaultPanel != null) {
            pageFaultPanel.setActionHandler(handler);
        }
    }

    private void createModels(Loader loader) {
        cpu = new CpuView(loader);
        hexdump = new HexdumpModel(loader);
        hexdump.setBaseAddress(Loader.TEXT_VA);
        hexdump.setRowCount(DEFAULT_HEX_ROWS);
        disasm = new DisassemblyModel(loader);
        disasm.setStartAddress(Loader.TEXT_VA);
        disasm.setCount(DEFAULT_DISASM_COUNT);
        stack = new StackModel(loader);
        stack.setEntryCount(DEFAULT_STACK_ENTRIES);
        memoryLab = new MemoryLabModel(loader);
        if (memoryPanel != null) {
            memoryPanel.setModel(memoryLab);
        }
        if (pageFaultModel == null) {
            pageFaultModel = new PageFaultStatsModel(loader);
        } else {
            pageFaultModel.setLoader(loader);
        }
    }

    private void buildTabs() {
        tabs = new JTabbedPane();
        tabs.addTab(null, buildRegisterTab());
        tabs.addTab(null, buildHexdumpTab());
        tabs.addTab(null, buildDisassemblyTab());
        tabs.addTab(null, buildStackTab());
        memoryPanel = new MemoryLabPanel(model, memoryLab);
        memoryPanel.setActionHandler(memoryLabActionHandler);
        tabs.addTab(null, memoryPanel);
        pageFaultPanel = new PageFaultPanel(model, pageFaultModel);
        pageFaultPanel.setActionHandler(memoryLabActionHandler);
        tabs.addTab(null, pageFaultPanel);
        add(tabs, BorderLayout.CENTER);
    }

    private JPanel buildRegisterTab() {
        registerModel = new RegisterTableModel();
        registerTable = new JTable(registerModel);
        registerTable.setFont(MONO);
        registerTable.setFillsViewportHeight(true);
        registerTable.setRowSelectionAllowed(false);
        registerTable.setColumnSelectionAllowed(false);
        JPanel panel = new JPanel(new BorderLayout());
        JScrollPane scroll = new JScrollPane(registerTable);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        panel.add(scroll, BorderLayout.CENTER);

        flagsLabel = new JLabel();
        JPanel flags = new JPanel(new java.awt.FlowLayout(
                java.awt.FlowLayout.LEFT, 8, 4));
        flags.add(flagsLabel);
        flags.add(cfBox);
        flags.add(zfBox);
        flags.add(sfBox);
        flags.add(ifBox);
        flags.add(ofBox);
        flags.add(pgBox);
        for (JCheckBox box : new JCheckBox[] {cfBox, zfBox, sfBox, ifBox,
                ofBox, pgBox}) {
            box.setEnabled(false);
            box.setOpaque(false);
        }
        panel.add(flags, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildHexdumpTab() {
        hexModel = new RowListModel();
        hexList = monoList(hexModel);
        return scrollOf(hexList);
    }

    private JPanel buildDisassemblyTab() {
        disasmModel = new RowListModel();
        disasmList = monoList(disasmModel);
        disasmList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                int index = disasmList.locationToIndex(event.getPoint());
                Rectangle bounds = index < 0 ? null
                        : disasmList.getCellBounds(index, index);
                if (bounds == null || !bounds.contains(event.getPoint())) {
                    return;
                }
                breakpointHandler.accept(disasm.getStartAddress()
                        + index * Decoder.LENGTH);
            }
        });
        return scrollOf(disasmList);
    }

    private JPanel buildStackTab() {
        stackModel = new RowListModel();
        stackList = monoList(stackModel);
        return scrollOf(stackList);
    }

    private static JList<String> monoList(ListModel<String> listModel) {
        JList<String> list = new JList<>(listModel);
        list.setFont(MONO);
        list.setFixedCellHeight(18);
        return list;
    }

    private static JPanel scrollOf(JList<String> list) {
        JScrollPane scroll = new JScrollPane(list,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    /**
     * Binds the views to a different machine, called when the session
     * changes.
     *
     * @param loader the new machine
     */
    public void setLoader(Loader loader) {
        createModels(loader);
        refresh();
    }

    /** Re-reads every visible string from the current messages. */
    public void applyTexts() {
        Messages messages = model.getMessages();
        tabs.setTitleAt(0, messages.get("view.tab.register"));
        tabs.setTitleAt(1, messages.get("view.tab.hexdump"));
        tabs.setTitleAt(2, messages.get("view.tab.disassembly"));
        tabs.setTitleAt(3, messages.get("view.tab.stack"));
        tabs.setTitleAt(4, messages.get("view.tab.memory"));
        tabs.setTitleAt(5, messages.get("view.tab.pagefault"));
        memoryPanel.applyTexts();
        pageFaultPanel.applyTexts();
        flagsLabel.setText(messages.get("view.flags"));
        registerModel.headers[0] = messages.get("view.column.register");
        registerModel.headers[1] = messages.get("view.column.hex");
        registerModel.headers[2] = messages.get("view.column.decimal");
        registerTable.getTableHeader().repaint();
    }

    /**
     * Formats a fresh consistent snapshot of every view. The main window
     * calls this under the machine controller's read lock; Swing painting
     * afterwards uses only the published rows and values.
     */
    public void refresh() {
        cpu.refresh();
        hexdump.refresh();
        disasm.refresh();
        stack.refresh();
        memoryPanel.refresh();
        pageFaultPanel.refresh();
        hexModel.setRows(formatRows(hexdump.getRowCount(), hexdump::getRow));
        disasmModel.setRows(formatRows(disasm.getCount(), disasm::getRow));
        stackModel.setRows(formatRows(stack.getEntryCount(), stack::getRow));
        registerModel.setValues(captureRegisterValues());
        cfBox.setSelected(cpu.isCf());
        zfBox.setSelected(cpu.isZf());
        sfBox.setSelected(cpu.isSf());
        ifBox.setSelected(cpu.isIf());
        ofBox.setSelected(cpu.isOf());
        pgBox.setSelected(cpu.isPagingEnabled());
    }

    private Object[][] captureRegisterValues() {
        Object[][] values = new Object[REGISTERS.length][3];
        for (int row = 0; row < REGISTERS.length; row++) {
            RegisterId id = REGISTERS[row];
            values[row][0] = id.name().toLowerCase(Locale.ROOT);
            values[row][1] = cpu.getHex(id);
            values[row][2] = cpu.getDecimal(id);
        }
        return values;
    }

    private static List<String> formatRows(int count,
            IntFunction<String> formatter) {
        List<String> rows = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            rows.add(formatter.apply(index));
        }
        return List.copyOf(rows);
    }

    /** A list model that publishes immutable rows only on the EDT. */
    private static final class RowListModel extends AbstractListModel<String> {
        private static final long serialVersionUID = 1L;

        private List<String> rows = List.of();

        @Override
        public int getSize() {
            return rows.size();
        }

        @Override
        public String getElementAt(int index) {
            return rows.get(index);
        }

        void setRows(List<String> updated) {
            if (rows.equals(updated)) {
                return;
            }
            List<String> previous = rows;
            if (previous.size() == updated.size()) {
                rows = updated;
                if (!updated.isEmpty()) {
                    fireContentsChanged(this, 0, updated.size() - 1);
                }
                return;
            }
            rows = List.of();
            if (!previous.isEmpty()) {
                fireIntervalRemoved(this, 0, previous.size() - 1);
            }
            rows = updated;
            if (!updated.isEmpty()) {
                fireIntervalAdded(this, 0, updated.size() - 1);
            }
        }
    }

    /** The register table serves values captured by {@link #refresh()}. */
    private final class RegisterTableModel extends AbstractTableModel {
        private static final long serialVersionUID = 1L;

        private String[] headers = {"", "", ""};
        private Object[][] values = new Object[REGISTERS.length][3];

        @Override
        public int getRowCount() {
            return REGISTERS.length;
        }

        @Override
        public int getColumnCount() {
            return 3;
        }

        @Override
        public String getColumnName(int column) {
            return headers[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            return values[row][column];
        }

        void setValues(Object[][] updated) {
            if (Arrays.deepEquals(values, updated)) {
                return;
            }
            values = updated;
            fireTableDataChanged();
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }
}