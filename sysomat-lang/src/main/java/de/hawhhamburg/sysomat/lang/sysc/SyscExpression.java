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
package de.hawhhamburg.sysomat.lang.sysc;

import java.util.List;

/**
 * An expression of the SysC stage 1 language. The concrete node
 * classes are nested static classes of this abstract base
 * (AGENTS.md forbids records and sealed types in the public API of
 * the lang module).
 *
 * <p>Nodes are produced by {@link SyscParser} and carry no type or
 * position information; the semantic analysis of task T6.2 works on
 * a parallel scope and reports errors with positions from the tokens.
 * For diagnostics the parser additionally stores the source line of
 * every expression via {@link #setLine(int)}.</p>
 */
public abstract class SyscExpression {

    private int line;
    private int column;
    private SyscType type;

    /**
     * The type this expression received during semantic analysis, or
     * {@code null} before the analysis ran. The code generator uses
     * it for character loads, pointer scaling and comparison
     * signedness.
     */
    public SyscType getAnalysisType() {
        return type;
    }

    /** Sets the analysis type; called by {@link SyscAnalyzer} only. */
    public void setAnalysisType(SyscType type) {
        this.type = type;
    }

    /**
     * The one-based source line of this expression, set by the parser
     * for error reporting and for the generated listing.
     */
    public int getLine() {
        return line;
    }

    /** Sets the source line; called by the parser only. */
    public void setLine(int line) {
        this.line = line;
    }

    /** The one-based source column of this expression. */
    public int getColumn() {
        return column;
    }

    /** Sets the source column; called by the parser only. */
    public void setColumn(int column) {
        this.column = column;
    }

    /** An integer literal, value in 0 to 2^32-1. */
    public static final class NumberLiteral extends SyscExpression {
        private final long value;

        public NumberLiteral(long value) {
            this.value = value;
        }

        public long getValue() {
            return value;
        }
    }

    /** A character literal, value in 0 to 255. */
    public static final class CharLiteral extends SyscExpression {
        private final char value;

        public CharLiteral(char value) {
            this.value = value;
        }

        public char getValue() {
            return value;
        }
    }

    /** A string literal; the semantic analysis stores its bytes in .data. */
    public static final class StringLiteral extends SyscExpression {
        private final String value;

        public StringLiteral(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }
    }

    /** A reference to a variable or parameter by name. */
    public static final class Variable extends SyscExpression {
        private final String name;

        public Variable(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }
    }

    /** A call of a function or of a function pointer variable. */
    public static final class Call extends SyscExpression {
        private final String name;
        private final List<SyscExpression> arguments;

        public Call(String name, List<SyscExpression> arguments) {
            this.name = name;
            this.arguments = arguments;
        }

        public String getName() {
            return name;
        }

        public List<SyscExpression> getArguments() {
            return arguments;
        }
    }

    /** The unary operators of the language. */
    public enum UnaryOp {
        /** Logical negation. */
        NOT,
        /** Arithmetic negation. */
        NEG,
        /** Bitwise complement. */
        COMPLEMENT,
        /** Pointer dereference. */
        DEREF,
        /** Address-of. */
        ADDRESS
    }

    /** A unary expression. */
    public static final class Unary extends SyscExpression {
        private final UnaryOp op;
        private final SyscExpression operand;

        public Unary(UnaryOp op, SyscExpression operand) {
            this.op = op;
            this.operand = operand;
        }

        public UnaryOp getOp() {
            return op;
        }

        public SyscExpression getOperand() {
            return operand;
        }
    }

    /** The binary operators of the language. */
    public enum BinaryOp {
        ADD, SUB, MUL, DIV, MOD,
        EQ, NE, LT, LE, GT, GE,
        LOGIC_AND, LOGIC_OR,
        BIT_AND, BIT_OR, BIT_XOR
    }

    /** A binary expression. */
    public static final class Binary extends SyscExpression {
        private final BinaryOp op;
        private final SyscExpression left;
        private final SyscExpression right;

        public Binary(BinaryOp op, SyscExpression left, SyscExpression right) {
            this.op = op;
            this.left = left;
            this.right = right;
        }

        public BinaryOp getOp() {
            return op;
        }

        public SyscExpression getLeft() {
            return left;
        }

        public SyscExpression getRight() {
            return right;
        }
    }

    /** An assignment {@code target = value}; the target is an lvalue. */
    public static final class Assign extends SyscExpression {
        private final SyscExpression target;
        private final SyscExpression value;

        public Assign(SyscExpression target, SyscExpression value) {
            this.target = target;
            this.value = value;
        }

        public SyscExpression getTarget() {
            return target;
        }

        public SyscExpression getValue() {
            return value;
        }
    }

    /** An index expression {@code base[index]}, used for arrays and pointers. */
    public static final class Index extends SyscExpression {
        private final SyscExpression base;
        private final SyscExpression index;

        public Index(SyscExpression base, SyscExpression index) {
            this.base = base;
            this.index = index;
        }

        public SyscExpression getBase() {
            return base;
        }

        public SyscExpression getIndex() {
            return index;
        }
    }
}