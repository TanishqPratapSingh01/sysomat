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

/**
 * One lexical token of the SysC stage 1 language
 * ({@code docs/sysc-grammar.ebnf}, task T6.1). Every token carries
 * its source position, line and column both one-based, so the parser
 * can report errors with position.
 */
public final class SyscToken {

    /** The token classes of the grammar. */
    public enum Kind {
        /** Identifier or keyword text; keywords are recognised by text. */
        IDENT,
        /** Decimal integer literal. */
        NUMBER,
        /** Character literal, for example {@code 'a'}. */
        CHAR_LITERAL,
        /** String literal, for example {@code "text"}. */
        STRING_LITERAL,
        /** Opening parenthesis. */
        LPAREN,
        /** Closing parenthesis. */
        RPAREN,
        /** Opening brace. */
        LBRACE,
        /** Closing brace. */
        RBRACE,
        /** Opening bracket. */
        LBRACKET,
        /** Closing bracket. */
        RBRACKET,
        /** Semicolon. */
        SEMI,
        /** Comma. */
        COMMA,
        /** {@code =} */
        ASSIGN,
        /** {@code ==} */
        EQUAL,
        /** {@code !=} */
        NOT_EQUAL,
        /** {@code <} */
        LESS,
        /** {@code >} */
        GREATER,
        /** {@code <=} */
        LESS_EQUAL,
        /** {@code >=} */
        GREATER_EQUAL,
        /** {@code &&} */
        AND_AND,
        /** {@code ||} */
        OR_OR,
        /** {@code !} */
        BANG,
        /** {@code ~} */
        TILDE,
        /** {@code +} */
        PLUS,
        /** {@code -} */
        MINUS,
        /** {@code *} */
        STAR,
        /** {@code /} */
        SLASH,
        /** {@code %} */
        PERCENT,
        /** {@code &} */
        AMP,
        /** {@code |} */
        PIPE,
        /** {@code ^} */
        CARET,
        /** End of input. */
        EOF
    }

    private final Kind kind;
    private final String text;
    private final int line;
    private final int column;

    /**
     * @param kind   the token class
     * @param text   the source text of the token
     * @param line   one-based source line
     * @param column one-based source column of the first character
     */
    public SyscToken(Kind kind, String text, int line, int column) {
        this.kind = kind;
        this.text = text;
        this.line = line;
        this.column = column;
    }

    public Kind getKind() {
        return kind;
    }

    public String getText() {
        return text;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }

    @Override
    public String toString() {
        return kind + " '" + text + "' at " + line + ":" + column;
    }
}