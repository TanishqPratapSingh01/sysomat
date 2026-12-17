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
 * A statement of the SysC stage 1 language. The concrete node classes
 * are nested static classes of this abstract base.
 */
public abstract class SyscStatement {

    private int line;
    private int column;

    /** The one-based source line of this statement. */
    public int getLine() {
        return line;
    }

    /** Sets the source line; called by the parser only. */
    public void setLine(int line) {
        this.line = line;
    }

    /** The one-based source column of this statement. */
    public int getColumn() {
        return column;
    }

    /** Sets the source column; called by the parser only. */
    public void setColumn(int column) {
        this.column = column;
    }

    /** A braced block of statements. */
    public static final class Block extends SyscStatement {
        private final List<SyscStatement> statements;

        public Block(List<SyscStatement> statements) {
            this.statements = statements;
        }

        public List<SyscStatement> getStatements() {
            return statements;
        }
    }

    /** {@code if (cond) then else otherwise}; the else part may be absent. */
    public static final class If extends SyscStatement {
        private final SyscExpression condition;
        private final SyscStatement thenBranch;
        private final SyscStatement elseBranch;

        public If(SyscExpression condition, SyscStatement thenBranch, SyscStatement elseBranch) {
            this.condition = condition;
            this.thenBranch = thenBranch;
            this.elseBranch = elseBranch;
        }

        public SyscExpression getCondition() {
            return condition;
        }

        public SyscStatement getThenBranch() {
            return thenBranch;
        }

        /** The else branch or {@code null}. */
        public SyscStatement getElseBranch() {
            return elseBranch;
        }
    }

    /** {@code while (cond) body}. */
    public static final class While extends SyscStatement {
        private final SyscExpression condition;
        private final SyscStatement body;

        public While(SyscExpression condition, SyscStatement body) {
            this.condition = condition;
            this.body = body;
        }

        public SyscExpression getCondition() {
            return condition;
        }

        public SyscStatement getBody() {
            return body;
        }
    }

    /**
     * {@code for (init; cond; step) body}. The init part is a statement
     * (an expression statement or a local declaration) or absent; the
     * step part is an expression or absent.
     */
    public static final class For extends SyscStatement {
        private final SyscStatement init;
        private final SyscExpression condition;
        private final SyscExpression step;
        private final SyscStatement body;

        public For(SyscStatement init, SyscExpression condition, SyscExpression step,
                SyscStatement body) {
            this.init = init;
            this.condition = condition;
            this.step = step;
            this.body = body;
        }

        public SyscStatement getInit() {
            return init;
        }

        public SyscExpression getCondition() {
            return condition;
        }

        public SyscExpression getStep() {
            return step;
        }

        public SyscStatement getBody() {
            return body;
        }
    }

    /** {@code return}; the value may be absent (void functions). */
    public static final class Return extends SyscStatement {
        private final SyscExpression value;

        public Return(SyscExpression value) {
            this.value = value;
        }

        /** The returned expression or {@code null}. */
        public SyscExpression getValue() {
            return value;
        }
    }

    /** An expression evaluated for its side effects. */
    public static final class ExpressionStatement extends SyscStatement {
        private final SyscExpression expression;

        public ExpressionStatement(SyscExpression expression) {
            this.expression = expression;
        }

        public SyscExpression getExpression() {
            return expression;
        }
    }

    /** A local variable declaration with optional initializer. */
    public static final class LocalDeclaration extends SyscStatement {
        private final SyscType type;
        private final String name;
        private final SyscExpression initializer;

        public LocalDeclaration(SyscType type, String name, SyscExpression initializer) {
            this.type = type;
            this.name = name;
            this.initializer = initializer;
        }

        public SyscType getType() {
            return type;
        }

        public String getName() {
            return name;
        }

        /** The initializer or {@code null}. */
        public SyscExpression getInitializer() {
            return initializer;
        }
    }

    /**
     * An {@code asm { ... }} block (AGENTS.md section 5). The lines are
     * kept verbatim and passed to the assembler; global variables are
     * reachable by name, local variables are not.
     */
    public static final class AsmBlock extends SyscStatement {
        private final List<String> lines;

        public AsmBlock(List<String> lines) {
            this.lines = lines;
        }

        public List<String> getLines() {
            return lines;
        }
    }
}