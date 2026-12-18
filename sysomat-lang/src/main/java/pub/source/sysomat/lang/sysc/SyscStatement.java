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
 * A statement of the SysC stage 1 language. The concrete node classes
 * are nested static classes of this abstract base.
 */
public abstract class SyscStatement {

    /**
     * Creates the base of a concrete statement node.
     */
    public SyscStatement() {
    }

    private int line;
    private int column;

    /**
     * The one-based source line of this statement.
     *
     * @return the source line
     */
    public int getLine() {
        return line;
    }

    /**
     * Sets the source line; called by the parser only.
     *
     * @param line the one-based source line
     */
    public void setLine(int line) {
        this.line = line;
    }

    /**
     * The one-based source column of this statement.
     *
     * @return the source column
     */
    public int getColumn() {
        return column;
    }

    /**
     * Sets the source column; called by the parser only.
     *
     * @param column the one-based source column
     */
    public void setColumn(int column) {
        this.column = column;
    }

    /** A braced block of statements. */
    public static final class Block extends SyscStatement {
        private final List<SyscStatement> statements;

        /**
         * Creates a block.
         *
         * @param statements the statements of the block, possibly empty
         */
        public Block(List<SyscStatement> statements) {
            this.statements = statements;
        }

        /**
         * The statements of the block.
         *
         * @return the statements in source order
         */
        public List<SyscStatement> getStatements() {
            return statements;
        }
    }

    /** {@code if (cond) then else otherwise}; the else part may be absent. */
    public static final class If extends SyscStatement {
        private final SyscExpression condition;
        private final SyscStatement thenBranch;
        private final SyscStatement elseBranch;

        /**
         * Creates an if statement.
         *
         * @param condition   the condition expression
         * @param thenBranch  the statement executed when the condition is true
         * @param elseBranch  the statement executed otherwise, or {@code null}
         */
        public If(SyscExpression condition, SyscStatement thenBranch, SyscStatement elseBranch) {
            this.condition = condition;
            this.thenBranch = thenBranch;
            this.elseBranch = elseBranch;
        }

        /**
         * The condition of the if statement.
         *
         * @return the condition expression
         */
        public SyscExpression getCondition() {
            return condition;
        }

        /**
         * The branch taken when the condition is true.
         *
         * @return the then-branch statement
         */
        public SyscStatement getThenBranch() {
            return thenBranch;
        }

        /**
         * The branch taken when the condition is false.
         *
         * @return the else-branch statement, or {@code null} when absent
         */
        public SyscStatement getElseBranch() {
            return elseBranch;
        }
    }

    /** {@code while (cond) body}. */
    public static final class While extends SyscStatement {
        private final SyscExpression condition;
        private final SyscStatement body;

        /**
         * Creates a while loop.
         *
         * @param condition the condition expression
         * @param body      the loop body statement
         */
        public While(SyscExpression condition, SyscStatement body) {
            this.condition = condition;
            this.body = body;
        }

        /**
         * The condition of the loop.
         *
         * @return the condition expression
         */
        public SyscExpression getCondition() {
            return condition;
        }

        /**
         * The body of the loop.
         *
         * @return the loop body statement
         */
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

        /**
         * Creates a for loop.
         *
         * @param init       the init statement, or {@code null}
         * @param condition  the condition expression, or {@code null}
         * @param step       the step expression, or {@code null}
         * @param body       the loop body statement
         */
        public For(SyscStatement init, SyscExpression condition, SyscExpression step,
                SyscStatement body) {
            this.init = init;
            this.condition = condition;
            this.step = step;
            this.body = body;
        }

        /**
         * The init part of the loop.
         *
         * @return the init statement, or {@code null} when absent
         */
        public SyscStatement getInit() {
            return init;
        }

        /**
         * The condition of the loop.
         *
         * @return the condition expression, or {@code null} when absent
         */
        public SyscExpression getCondition() {
            return condition;
        }

        /**
         * The step part of the loop.
         *
         * @return the step expression, or {@code null} when absent
         */
        public SyscExpression getStep() {
            return step;
        }

        /**
         * The body of the loop.
         *
         * @return the loop body statement
         */
        public SyscStatement getBody() {
            return body;
        }
    }

    /** {@code return}; the value may be absent (void functions). */
    public static final class Return extends SyscStatement {
        private final SyscExpression value;

        /**
         * Creates a return statement.
         *
         * @param value the returned expression, or {@code null} for a
         *        bare {@code return} in a void function
         */
        public Return(SyscExpression value) {
            this.value = value;
        }

        /**
         * The returned expression.
         *
         * @return the value expression, or {@code null} when absent
         */
        public SyscExpression getValue() {
            return value;
        }
    }

    /** An expression evaluated for its side effects. */
    public static final class ExpressionStatement extends SyscStatement {
        private final SyscExpression expression;

        /**
         * Creates an expression statement.
         *
         * @param expression the expression to evaluate for its side effects
         */
        public ExpressionStatement(SyscExpression expression) {
            this.expression = expression;
        }

        /**
         * The expression of the statement.
         *
         * @return the expression
         */
        public SyscExpression getExpression() {
            return expression;
        }
    }

    /** A local variable declaration with optional initializer. */
    public static final class LocalDeclaration extends SyscStatement {
        private final SyscType type;
        private final String name;
        private final SyscExpression initializer;

        /**
         * Creates a local variable declaration.
         *
         * @param type        the declared type, arrays allowed
         * @param name        the variable name
         * @param initializer the initializer, or {@code null} when absent
         */
        public LocalDeclaration(SyscType type, String name, SyscExpression initializer) {
            this.type = type;
            this.name = name;
            this.initializer = initializer;
        }

        /**
         * The declared type of the variable.
         *
         * @return the variable type, possibly an array type
         */
        public SyscType getType() {
            return type;
        }

        /**
         * The name of the variable.
         *
         * @return the variable name
         */
        public String getName() {
            return name;
        }

        /**
         * The initializer of the declaration.
         *
         * @return the initializer expression, or {@code null} when absent
         */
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

        /**
         * Creates an asm block.
         *
         * @param lines the assembler lines verbatim, without line breaks
         *        and without empty lines
         */
        public AsmBlock(List<String> lines) {
            this.lines = lines;
        }

        /**
         * The assembler lines of the block.
         *
         * @return the lines in source order
         */
        public List<String> getLines() {
            return lines;
        }
    }
}
