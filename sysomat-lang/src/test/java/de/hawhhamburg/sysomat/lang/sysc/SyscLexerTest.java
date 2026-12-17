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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for the SysC lexer of task T6.1: positive tests per token
 * class and negative tests with line and column for every lexical
 * error.
 */
class SyscLexerTest {

    private static List<SyscToken> tokenize(String source) throws SyscException {
        return SyscLexer.tokenize(source);
    }

    private static SyscToken at(List<SyscToken> tokens, int index) {
        return tokens.get(index);
    }

    // --- positive tests per token class ---

    @Test
    void emptySourceYieldsOnlyEof() throws SyscException {
        List<SyscToken> tokens = tokenize("");
        assertEquals(1, tokens.size());
        assertEquals(SyscToken.Kind.EOF, at(tokens, 0).getKind());
        assertEquals(1, at(tokens, 0).getLine());
        assertEquals(1, at(tokens, 0).getColumn());
    }

    @Test
    void lexesIdentifiersAndPunctuation() throws SyscException {
        List<SyscToken> tokens = tokenize("int x;");
        assertEquals(4, tokens.size());
        assertEquals(SyscToken.Kind.IDENT, at(tokens, 0).getKind());
        assertEquals("int", at(tokens, 0).getText());
        assertEquals(1, at(tokens, 0).getLine());
        assertEquals(1, at(tokens, 0).getColumn());
        assertEquals("x", at(tokens, 1).getText());
        assertEquals(5, at(tokens, 1).getColumn());
        assertEquals(SyscToken.Kind.SEMI, at(tokens, 2).getKind());
        assertEquals(SyscToken.Kind.EOF, at(tokens, 3).getKind());
    }

    @Test
    void tracksLinesAndColumns() throws SyscException {
        List<SyscToken> tokens = tokenize("int a\n  char b");
        assertEquals(1, at(tokens, 0).getLine());
        assertEquals(1, at(tokens, 0).getColumn());
        assertEquals("a", at(tokens, 1).getText());
        assertEquals(1, at(tokens, 1).getLine());
        assertEquals(5, at(tokens, 1).getColumn());
        assertEquals("char", at(tokens, 2).getText());
        assertEquals(2, at(tokens, 2).getLine());
        assertEquals(3, at(tokens, 2).getColumn());
        assertEquals("b", at(tokens, 3).getText());
        assertEquals(2, at(tokens, 3).getLine());
        assertEquals(8, at(tokens, 3).getColumn());
    }

    @Test
    void lexesAllTwoCharacterOperators() throws SyscException {
        List<SyscToken> tokens = tokenize("== != <= >= && ||");
        assertEquals(SyscToken.Kind.EQUAL, at(tokens, 0).getKind());
        assertEquals(SyscToken.Kind.NOT_EQUAL, at(tokens, 1).getKind());
        assertEquals(SyscToken.Kind.LESS_EQUAL, at(tokens, 2).getKind());
        assertEquals(SyscToken.Kind.GREATER_EQUAL, at(tokens, 3).getKind());
        assertEquals(SyscToken.Kind.AND_AND, at(tokens, 4).getKind());
        assertEquals(SyscToken.Kind.OR_OR, at(tokens, 5).getKind());
        assertEquals(SyscToken.Kind.EOF, at(tokens, 6).getKind());
    }

    @Test
    void lexesAllSingleCharacterOperators() throws SyscException {
        List<SyscToken> tokens = tokenize("= < > ! ~ + - * / % & | ^");
        SyscToken.Kind[] expected = {
            SyscToken.Kind.ASSIGN, SyscToken.Kind.LESS, SyscToken.Kind.GREATER,
            SyscToken.Kind.BANG, SyscToken.Kind.TILDE, SyscToken.Kind.PLUS,
            SyscToken.Kind.MINUS, SyscToken.Kind.STAR, SyscToken.Kind.SLASH,
            SyscToken.Kind.PERCENT, SyscToken.Kind.AMP, SyscToken.Kind.PIPE,
            SyscToken.Kind.CARET
        };
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], at(tokens, i).getKind(), "operator " + i);
        }
    }

    @Test
    void lexesNumberLiteral() throws SyscException {
        List<SyscToken> tokens = tokenize("4294967295");
        assertEquals(SyscToken.Kind.NUMBER, at(tokens, 0).getKind());
        assertEquals("4294967295", at(tokens, 0).getText());
    }

    @Test
    void lexesCharLiteral() throws SyscException {
        List<SyscToken> tokens = tokenize("'a'");
        assertEquals(SyscToken.Kind.CHAR_LITERAL, at(tokens, 0).getKind());
        assertEquals("'a'", at(tokens, 0).getText());
    }

    @Test
    void lexesStringLiteral() throws SyscException {
        List<SyscToken> tokens = tokenize("\"hello world\"");
        assertEquals(SyscToken.Kind.STRING_LITERAL, at(tokens, 0).getKind());
        assertEquals("hello world", at(tokens, 0).getText());
    }

    @Test
    void lexesEmptyStringLiteral() throws SyscException {
        List<SyscToken> tokens = tokenize("\"\"");
        assertEquals(SyscToken.Kind.STRING_LITERAL, at(tokens, 0).getKind());
        assertEquals("", at(tokens, 0).getText());
    }

    // --- negative tests with position ---

    @Test
    void rejectsUnexpectedCharacter() {
        SyscException error = assertThrows(SyscException.class,
                () -> tokenize("int @;"));
        assertEquals(1, error.getLine());
        assertEquals(5, error.getColumn());
        assertTrue(error.getMessage().contains("unexpected character"),
                error.getMessage());
    }

    @Test
    void rejectsUnterminatedStringLiteral() {
        SyscException error = assertThrows(SyscException.class,
                () -> tokenize("char* s = \"abc;\nint x;"));
        assertEquals(1, error.getLine());
        assertEquals(11, error.getColumn());
        assertTrue(error.getMessage().contains("unterminated string"),
                error.getMessage());
    }

    @Test
    void rejectsEmptyCharLiteral() {
        SyscException error = assertThrows(SyscException.class,
                () -> tokenize("char c = '';"));
        assertEquals(1, error.getLine());
        assertEquals(10, error.getColumn());
        assertTrue(error.getMessage().contains("unterminated character literal"),
                error.getMessage());
    }

    @Test
    void rejectsMultiCharacterCharLiteral() {
        SyscException error = assertThrows(SyscException.class,
                () -> tokenize("char c = 'ab';"));
        assertEquals(1, error.getLine());
        assertEquals(10, error.getColumn());
        assertTrue(error.getMessage().contains("exactly one character"),
                error.getMessage());
    }

    @Test
    void rejectsNumberAbove32Bits() {
        SyscException error = assertThrows(SyscException.class,
                () -> tokenize("int x = 4294967296;"));
        assertEquals(1, error.getLine());
        assertEquals(9, error.getColumn());
        assertTrue(error.getMessage().contains("exceeds 32 bits"),
                error.getMessage());
    }

    @Test
    void errorMessageCarriesPosition() {
        SyscException error = assertThrows(SyscException.class,
                () -> tokenize("int x = @;"));
        assertTrue(error.getMessage().contains("line 1, column 9"),
                error.getMessage());
    }
}