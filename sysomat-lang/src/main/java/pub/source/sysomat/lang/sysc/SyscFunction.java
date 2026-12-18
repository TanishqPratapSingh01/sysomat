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
package pub.source.sysomat.lang.sysc;

import java.util.List;

/**
 * A function declaration of the SysC stage 1 language, including the
 * attributes {@code __kernel} and {@code __interrupt(n)}
 * (AGENTS.md sections 3.3 and 5).
 */
public final class SyscFunction {

    /** One declared parameter. */
    public static final class Parameter {
        private final SyscType type;
        private final String name;

        /**
         * Creates a parameter declaration.
         *
         * @param type the declared parameter type
         * @param name the parameter name within the function body
         */
        public Parameter(SyscType type, String name) {
            this.type = type;
            this.name = name;
        }

        /**
         * The declared type of the parameter.
         *
         * @return the parameter type
         */
        public SyscType getType() {
            return type;
        }

        /**
         * The name of the parameter.
         *
         * @return the parameter name
         */
        public String getName() {
            return name;
        }
    }

    private final SyscType returnType;
    private final String name;
    private final List<Parameter> parameters;
    private final SyscStatement.Block body;
    private final boolean kernel;
    private final int interruptVector;
    private final int line;
    private final int column;

    /**
     * Creates a function declaration.
     *
     * @param returnType      the declared return type, {@code void} allowed
     * @param name            the function name
     * @param parameters      the declared parameters, may be empty
     * @param body            the function body block
     * @param kernel          whether the {@code __kernel} attribute is present
     * @param interruptVector the {@code __interrupt(n)} vector, or {@code -1}
     * @param line            the one-based source line of the declaration
     * @param column          the one-based source column of the declaration
     */
    public SyscFunction(SyscType returnType, String name, List<Parameter> parameters,
            SyscStatement.Block body, boolean kernel, int interruptVector, int line,
            int column) {
        this.returnType = returnType;
        this.name = name;
        this.parameters = parameters;
        this.body = body;
        this.kernel = kernel;
        this.interruptVector = interruptVector;
        this.line = line;
        this.column = column;
    }

    /**
     * The declared return type of the function.
     *
     * @return the return type, {@code void} allowed
     */
    public SyscType getReturnType() {
        return returnType;
    }

    /**
     * The name of the function.
     *
     * @return the function name
     */
    public String getName() {
        return name;
    }

    /**
     * The declared parameters of the function.
     *
     * @return the parameters in declaration order, possibly empty
     */
    public List<Parameter> getParameters() {
        return parameters;
    }

    /**
     * The body of the function.
     *
     * @return the body block
     */
    public SyscStatement.Block getBody() {
        return body;
    }

    /**
     * Whether the function carries the {@code __kernel} attribute.
     *
     * @return {@code true} for a {@code __kernel} function
     */
    public boolean isKernel() {
        return kernel;
    }

    /**
     * The IDT vector of the {@code __interrupt(n)} attribute, or
     * {@code -1} when absent.
     *
     * @return the interrupt vector, or {@code -1} when the function is
     *         no interrupt handler
     */
    public int getInterruptVector() {
        return interruptVector;
    }

    /**
     * The one-based source line of the declaration.
     *
     * @return the source line
     */
    public int getLine() {
        return line;
    }

    /**
     * The one-based source column of the declaration.
     *
     * @return the source column
     */
    public int getColumn() {
        return column;
    }
}
