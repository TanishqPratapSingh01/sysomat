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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Tests for the disassembler of task T4.1 (AGENTS.md section 5): every
 * instruction family round-trips back to the same bytes, symbolic
 * rendering uses the symbol table, and unknown opcodes fall back to
 * {@code db} data so that no byte is lost.
 */
class DisassemblerTest {

    private final Assembler assembler = new Assembler();

    // --- single instruction rendering ---

    @Test
    void rendersEveryInstructionFamily() {
        Map<String, Integer> noSymbols = Collections.emptyMap();
        assertRenders("nop", noSymbols);
        assertRenders("cdq", noSymbols);
        assertRenders("hlt", noSymbols);
        assertRenders("cli", noSymbols);
        assertRenders("sti", noSymbols);
        assertRenders("iret", noSymbols);
        assertRenders("ret", noSymbols);
        assertRenders("mov eax, 5", noSymbols);
        assertRenders("mov eax, [ebx+4]", noSymbols);
        assertRenders("mov [0x401000], eax", noSymbols);
        assertRenders("mov [0x401000], 7", noSymbols);
        assertRenders("mov [ebx+4], al", noSymbols);
        assertRenders("mov eax, ebx", noSymbols);
        assertRenders("mov eax, cr3", noSymbols);
        assertRenders("mov cr3, eax", noSymbols);
        assertRenders("movzx eax, byte [0x100]", noSymbols);
        assertRenders("movzx eax, word [0x100]", noSymbols);
        assertRenders("movsx edx, byte al", noSymbols);
        assertRenders("movsx ecx, word [ebx+2]", noSymbols);
        assertRenders("lea eax, [ebx+8]", noSymbols);
        assertRenders("xchg eax, ebx", noSymbols);
        assertRenders("xchg eax, [0x500]", noSymbols);
        assertRenders("add eax, ebx", noSymbols);
        assertRenders("add eax, 5", noSymbols);
        assertRenders("add [0x200], ebx", noSymbols);
        assertRenders("add [0x200], 6", noSymbols);
        assertRenders("sub ecx, edx", noSymbols);
        assertRenders("cmp eax, 1", noSymbols);
        assertRenders("test eax, eax", noSymbols);
        assertRenders("inc eax", noSymbols);
        assertRenders("dec [0x300]", noSymbols);
        assertRenders("neg ebx", noSymbols);
        assertRenders("not [eax]", noSymbols);
        assertRenders("div ecx", noSymbols);
        assertRenders("idiv [ebp]", noSymbols);
        assertRenders("push eax", noSymbols);
        assertRenders("pop [esp]", noSymbols);
        assertRenders("shl eax, 3", noSymbols);
        assertRenders("shr ebx, cl", noSymbols);
        assertRenders("sar [0x400], 1", noSymbols);
        assertRenders("mov eax, [0x100]", noSymbols);
        assertRenders("mov eax, [ebx]", noSymbols);
        assertRenders("mov eax, [ebx-8]", noSymbols);
        assertRenders("mov eax, [ebx+ecx*4+16]", noSymbols);
        assertRenders("mov eax, [ebx+ecx*1]", noSymbols);
        assertRenders("mov eax, [ebx+ecx*2-4]", noSymbols);
        assertRenders("jmp eax", noSymbols);
        assertRenders("jmp [0x700]", noSymbols);
        assertRenders("int 0x80", noSymbols);
        assertRenders("in eax, 0x60", noSymbols);
        assertRenders("out 0x61, eax", noSymbols);
        assertRenders("in eax, edx", noSymbols);
        assertRenders("out edx, eax", noSymbols);
        assertRenders("lidt [0x800]", noSymbols);
    }

    @Test
    void rendersJumpsRelativeToTheirTarget() throws AssemblerException {
        // jmp +0x10 and call -0x40 must come back with the same displacement
        Program program = assembler.assemble("jmp 0x400010\ncall 0x400000\nnop");
        Segment text = program.getSegment(".text");
        Listing listing = Disassembler.disassembleCode(text, program.getSymbols());
        assertEquals("jmp 0x400010", listing.get(0).getText());
        assertEquals("call 0x400000", listing.get(1).getText());
    }

    @Test
    void usesSymbolNamesForJumpTargets() throws AssemblerException {
        Program program = assembler.assemble(
                "section .text\n"
                + "start:\n"
                + "    jmp loop\n"
                + "loop:\n"
                + "    nop\n");
        Listing listing = Disassembler.disassembleCode(
                program.getSegment(".text"), program.getSymbols());
        assertEquals("jmp loop", listing.get(0).getText(),
                "the forward reference renders as the label name");
    }

    @Test
    void unknownOpcodeRendersAsData() throws AssemblerException {
        // 0x7F is not a defined opcode; the bytes must survive as db data
        byte[] image = new byte[16];
        image[0] = 0x7F;
        Segment segment = new Segment(".text", 0x400000, Segment.FLAG_EXECUTABLE, image);
        Listing listing = Disassembler.disassembleCode(segment, Collections.emptyMap());
        assertEquals(1, listing.size());
        assertTrue(listing.get(0).getText().startsWith("db "),
                listing.get(0).getText());
        assertArrayEquals(image, listing.get(0).getBytes());
    }

    @Test
    void disassembleInstructionReturnsNullForUnknownOpcode() {
        byte[] image = new byte[16];
        image[0] = 0x7F;
        assertNull(Disassembler.disassembleInstruction(image, 0x400000,
                Collections.emptyMap()));
    }

    // --- data segments ---

    @Test
    void dataSegmentsRenderAsDdWithDbTail() throws AssemblerException {
        Program program = assembler.assemble(
                "section .data\n"
                + "    dd 0x11223344\n"
                + "    dd 0x55667788\n"
                + "    db 1, 2\n");
        Segment data = program.getSegment(".data");
        Listing listing = Disassembler.disassembleData(data);
        assertEquals(3, listing.size());
        assertEquals("dd 0x11223344", listing.get(0).getText());
        assertEquals("dd 0x55667788", listing.get(1).getText());
        assertEquals("db 0x1, 0x2", listing.get(2).getText());
    }

    // --- round trip ---

    @Test
    void codeRoundTripsThroughTheAssembler() throws AssemblerException {
        String source = String.join("\n",
                "section .text",
                "start:",
                "    nop",
                "    mov eax, 5",
                "    mov eax, [ebx+4]",
                "    mov [0x401000], eax",
                "    mov [ebx+4], al",
                "    mov eax, ebx",
                "    movzx eax, byte [0x100]",
                "    movsx edx, byte al",
                "    lea eax, [ebx+8]",
                "    xchg eax, ebx",
                "    add eax, ebx",
                "    add eax, 5",
                "    add [0x200], ebx",
                "    cmp eax, 1",
                "    test eax, eax",
                "    inc eax",
                "    dec [0x300]",
                "    div ecx",
                "    push eax",
                "    pop [esp]",
                "    shl eax, 3",
                "    shr ebx, cl",
                "    sar [0x400], 1",
                "    mov eax, [ebx+ecx*4+16]",
                "    jmp start",
                "    call start",
                "    jmp eax",
                "    int 0x80",
                "    in eax, 0x60",
                "    out 0x61, eax",
                "    lidt [0x800]",
                "    hlt",
                "    ret");
        assertRoundTrip(source, ".text");
    }

    @Test
    void dataRoundTripsThroughTheAssembler() throws AssemblerException {
        String source = String.join("\n",
                "section .data",
                "    dd 0x11223344",
                "    dd 0xDEADBEEF",
                "    dw 0x1234",
                "    db 1, 2, 3");
        Program program = assembler.assemble(source);
        Segment data = program.getSegment(".data");
        assertNotNull(data);

        Listing listing = Disassembler.disassembleData(data);
        StringBuilder rebuilt = new StringBuilder("section .data\n");
        for (ListingLine line : listing.getLines()) {
            rebuilt.append("    ").append(line.getText()).append('\n');
        }
        Program again = assembler.assemble(rebuilt.toString());
        assertArrayEquals(data.getData(), again.getSegment(".data").getData());
    }

    // --- helpers ---

    private void assertRenders(String source, Map<String, Integer> symbols) {
        byte[] encoded = encodeOne(source);
        String text = Disassembler.disassembleInstruction(encoded, 0x400000, symbols);
        assertNotNull(text, "no disassembly for: " + source);
        // re-assembling the rendered text must give the same bytes
        byte[] again = encodeOne(text);
        assertArrayEquals(encoded, again, "round trip failed for: " + source);
    }

    private byte[] encodeOne(String source) {
        try {
            Program program = assembler.assemble("section .text\n" + source);
            return program.getSegment(".text").getData();
        } catch (AssemblerException e) {
            throw new AssertionError("assembling failed: " + source, e);
        }
    }

    private void assertRoundTrip(String source, String section)
            throws AssemblerException {
        Program program = assembler.assemble(source);
        Segment original = program.getSegment(section);
        assertNotNull(original);
        // empty symbols: jumps render as hex, which the rebuilt source
        // can assemble again without labels
        Listing listing = Disassembler.disassembleCode(
                original, Collections.emptyMap());
        StringBuilder rebuilt = new StringBuilder("section " + section + "\n");
        for (ListingLine line : listing.getLines()) {
            rebuilt.append("    ").append(line.getText()).append('\n');
        }
        Program again = assembler.assemble(rebuilt.toString());
        assertArrayEquals(original.getData(), again.getSegment(section).getData(),
                "round trip failed for " + section);
    }
}