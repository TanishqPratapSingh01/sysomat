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
import java.awt.FlowLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;

/**
 * The thin Swing control bar of task T7.3. All execution behavior lives
 * in {@link MachineController} and all reset behavior in {@link AppModel};
 * this panel only invokes them and renders their state.
 */
public final class MachineControls extends JPanel {

    private static final long serialVersionUID = 1L;

    /** The application model used for messages and full machine reset. */
    private final AppModel model;
    /** The execution controller invoked by the buttons and tempo slider. */
    private final MachineController controller;

    /** Button single-stepping one instruction. */
    private final JButton stepButton = new JButton();
    /** Button stepping through the events of one instruction in the display. */
    private final JButton microStepButton = new JButton();
    /** Button starting continuous execution. */
    private final JButton runButton = new JButton();
    /** Button pausing continuous execution. */
    private final JButton pauseButton = new JButton();
    /** Button resetting the machine to its initial state. */
    private final JButton resetButton = new JButton();
    /** Slider selecting the execution speed in instructions per second. */
    private final JSlider tempoSlider = new JSlider(
            MachineController.MIN_INSTRUCTIONS_PER_SECOND,
            MachineController.MAX_INSTRUCTIONS_PER_SECOND,
            MachineController.DEFAULT_INSTRUCTIONS_PER_SECOND);
    /** Label showing the current tempo value. */
    private final JLabel tempoLabel = new JLabel();
    /** Label captions the tempo slider. */
    private final JLabel tempoCaption = new JLabel();
    /** Label showing the current controller stop state. */
    private final JLabel stateLabel = new JLabel();
    /** Label hinting at breakpoint handling. */
    private final JLabel breakpointHint = new JLabel();

    /**
     * Creates the control bar and wires all buttons, the tempo slider
     * and the state labels to the given model and controller.
     *
     * @param model the application model used for full machine reset
     * @param controller the execution controller
     */
    public MachineControls(AppModel model, MachineController controller) {
        if (model == null || controller == null) {
            throw new IllegalArgumentException(
                    "model and controller must not be null");
        }
        this.model = model;
        this.controller = controller;
        setLayout(new BorderLayout());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        buttons.add(stepButton);
        buttons.add(microStepButton);
        buttons.add(runButton);
        buttons.add(pauseButton);
        buttons.add(resetButton);
        add(buttons, BorderLayout.CENTER);

        JPanel settings = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        settings.add(tempoCaption);
        settings.add(tempoSlider);
        settings.add(tempoLabel);
        settings.add(stateLabel);
        settings.add(breakpointHint);
        add(settings, BorderLayout.SOUTH);

        stepButton.addActionListener(event -> controller.step());
        microStepButton.addActionListener(event -> controller.microStep());
        runButton.addActionListener(event -> controller.run());
        pauseButton.addActionListener(event -> controller.pause());
        resetButton.addActionListener(event -> {
            controller.pauseAndWait();
            model.resetMachine();
        });
        tempoSlider.addChangeListener(event -> {
            controller.setInstructionsPerSecond(tempoSlider.getValue());
            updateTempoLabel();
        });
        applyTexts();
        refresh();
    }

    /** Re-reads all visible control texts from the current bundle. */
    public void applyTexts() {
        Messages messages = model.getMessages();
        stepButton.setText(messages.get("control.step"));
        microStepButton.setText(messages.get("control.microstep"));
        runButton.setText(messages.get("control.run"));
        pauseButton.setText(messages.get("control.pause"));
        resetButton.setText(messages.get("control.reset"));
        resetButton.setToolTipText(messages.get("control.reset.tip"));
        tempoCaption.setText(messages.get("control.tempo"));
        tempoSlider.setToolTipText(messages.get("control.tempo.tip"));
        breakpointHint.setText(messages.get("control.breakpoint.hint"));
        updateTempoLabel();
    }

    private void updateTempoLabel() {
        tempoLabel.setText(model.getMessages().get("control.tempo.value",
                controller.getInstructionsPerSecond()));
    }

    /** Updates button enablement and the displayed controller state. */
    public void refresh() {
        boolean running = controller.isRunning();
        stepButton.setEnabled(!running);
        microStepButton.setEnabled(!running && controller.canMicroStep());
        runButton.setEnabled(!running);
        pauseButton.setEnabled(running);
        updateTempoLabel();

        Messages messages = model.getMessages();
        String stateKey;
        if (running) {
            stateKey = "control.state.running";
        } else {
            switch (controller.getStopReason()) {
                case BREAKPOINT:
                    stateKey = "control.state.breakpoint";
                    break;
                case STOPPED:
                    stateKey = "control.state.stopped";
                    break;
                case CRASHED:
                    stateKey = "control.state.crashed";
                    break;
                case ERROR:
                    stateKey = "control.state.error";
                    break;
                case NONE:
                case PAUSED:
                default:
                    stateKey = "control.state.paused";
                    break;
            }
        }
        stateLabel.setText(messages.get(stateKey));
        RuntimeException error = controller.getLastError();
        stateLabel.setToolTipText(error == null ? null : error.toString());
    }
}