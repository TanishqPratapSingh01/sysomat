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

import de.hawhhamburg.sysomat.kernel.Process;
import de.hawhhamburg.sysomat.kernel.ProcessState;
import de.hawhhamburg.sysomat.lang.Assembler;
import de.hawhhamburg.sysomat.lang.Loader;
import de.hawhhamburg.sysomat.lang.Program;
import de.hawhhamburg.sysomat.machine.cpu.CpuState;
import org.junit.jupiter.api.Test;

/**
 * Tests for task T6.4: the code generator for functions, recursion,
 * pointers, arrays, {@code char} and strings. The acceptance criteria
 * ask for golden tests of recursion, pointer arithmetic, array
 * indexing and string output; a golden listing of the calling
 * convention and end-to-end runs on the machine complement them.
 */
class SyscCodegenAdvancedTest {

    private static final int RAM = 4 * 1024 * 1024;

    private final Assembler assembler = new Assembler();

    private static String generate(String source) throws Exception {
        SyscUnit unit = new SyscParser(source).parseUnit();
        SyscAnalyzer.analyze(unit);
        return SyscCodeGenerator.generate(unit);
    }

    /** Runs the generated program and returns the exit code. */
    private int runForExitCode(String source) throws Exception {
        return runForExitCode(source, new Loader(RAM));
    }

    private int runForExitCode(String source, Loader loader) throws Exception {
        Program program = assembler.assemble(generate(source));
        loader.load(program);
        Process first = loader.getKernel().getRunning();
        for (int i = 0; i < 20000; i++) {
            CpuState state = loader.getCpu().getState();
            if (state == CpuState.STOPPED || state == CpuState.CRASHED) {
                break;
            }
            if (loader.getCpu().run(1) == 0) {
                loader.getCpu().idle();
            }
        }
        assertEquals(ProcessState.TERMINATED, first.getState(),
                "faultVector " + first.getFaultVector());
        assertEquals(0, first.getFaultVector());
        return first.getExitCode();
    }

    // --- calling convention ---

    /**
     * Golden listing of the calling convention from AGENTS.md section
     * 5: arguments pushed right to left, caller removes them, result
     * in {@code eax}, parameters readable at {@code [ebp+8]} and up.
     */
    @Test
    void goldenCallingConvention() throws Exception {
        String source = String.join("\n",
                "int add(int a, int b) { return a + b; }",
                "int main() { return add(1, 2); }");
        String expected = String.join("\n",
                "section .text",
                "_start:",
                "    call main",
                "    mov ebx, eax    ; exit code from main",
                "    mov eax, 1      ; syscall exit",
                "    int 0x80",
                "    hlt",
                "add:",
                "    push ebp    ; sysc 1",
                "    mov ebp, esp    ; sysc 1",
                "    mov eax, [ebp+8]    ; sysc 1",
                "    push eax    ; sysc 1",
                "    mov eax, [ebp+12]    ; sysc 1",
                "    mov ecx, eax    ; sysc 1",
                "    pop eax    ; sysc 1",
                "    add eax, ecx    ; sysc 1",
                "    mov esp, ebp    ; sysc 1",
                "    pop ebp    ; sysc 1",
                "    ret    ; sysc 1",
                "    mov esp, ebp    ; sysc 1",
                "    pop ebp    ; sysc 1",
                "    ret    ; sysc 1",
                "main:",
                "    push ebp    ; sysc 2",
                "    mov ebp, esp    ; sysc 2",
                "    mov eax, 2    ; sysc 2",
                "    push eax    ; sysc 2",
                "    mov eax, 1    ; sysc 2",
                "    push eax    ; sysc 2",
                "    call add    ; sysc 2",
                "    add esp, 8    ; sysc 2",
                "    mov esp, ebp    ; sysc 2",
                "    pop ebp    ; sysc 2",
                "    ret    ; sysc 2",
                "    mov esp, ebp    ; sysc 2",
                "    pop ebp    ; sysc 2",
                "    ret    ; sysc 2",
                "");
        assertEquals(expected, generate(source));
    }

    @Test
    void nestedCallsEvaluateArgumentsRightToLeft() throws Exception {
        String source = String.join("\n",
                "int add3(int a, int b, int c) { return a + b + c; }",
                "int main() {",
                "  return add3(1, add3(2, 3, 4), 10);",
                "}");
        assertEquals(20, runForExitCode(source));
    }

    /**
     * Golden listing of a recursive function: the parameter lives at
     * {@code [ebp+8]}, the recursive call pushes its argument and
     * removes it again after the call.
     */
    @Test
    void goldenRecursionListing() throws Exception {
        String source = String.join("\n",
                "int fact(int n) {",
                "  if (n <= 1) {",
                "    return 1;",
                "  }",
                "  return n * fact(n - 1);",
                "}",
                "int main() {",
                "  return fact(5);",
                "}");
        String expected = String.join("\n",
                "section .text",
                "_start:",
                "    call main",
                "    mov ebx, eax    ; exit code from main",
                "    mov eax, 1      ; syscall exit",
                "    int 0x80",
                "    hlt",
                "fact:",
                "    push ebp    ; sysc 1",
                "    mov ebp, esp    ; sysc 1",
                "    mov eax, [ebp+8]    ; sysc 2",
                "    push eax    ; sysc 2",
                "    mov eax, 1    ; sysc 2",
                "    mov ecx, eax    ; sysc 2",
                "    pop eax    ; sysc 2",
                "    cmp eax, ecx    ; sysc 2",
                "    mov eax, 0    ; sysc 2",
                "    jg .L1    ; sysc 2",
                "    mov eax, 1    ; sysc 2",
                "    .L1:    ; sysc 2",
                "    test eax, eax    ; sysc 2",
                "    jz .L2    ; sysc 2",
                "    mov eax, 1    ; sysc 3",
                "    mov esp, ebp    ; sysc 3",
                "    pop ebp    ; sysc 3",
                "    ret    ; sysc 3",
                "    .L2:    ; sysc 2",
                "    mov eax, [ebp+8]    ; sysc 5",
                "    push eax    ; sysc 5",
                "    mov eax, [ebp+8]    ; sysc 5",
                "    push eax    ; sysc 5",
                "    mov eax, 1    ; sysc 5",
                "    mov ecx, eax    ; sysc 5",
                "    pop eax    ; sysc 5",
                "    sub eax, ecx    ; sysc 5",
                "    push eax    ; sysc 5",
                "    call fact    ; sysc 5",
                "    add esp, 4    ; sysc 5",
                "    mov ecx, eax    ; sysc 5",
                "    pop eax    ; sysc 5",
                "    imul eax, ecx    ; sysc 5",
                "    mov esp, ebp    ; sysc 5",
                "    pop ebp    ; sysc 5",
                "    ret    ; sysc 5",
                "    mov esp, ebp    ; sysc 1",
                "    pop ebp    ; sysc 1",
                "    ret    ; sysc 1",
                "main:",
                "    push ebp    ; sysc 7",
                "    mov ebp, esp    ; sysc 7",
                "    mov eax, 5    ; sysc 8",
                "    push eax    ; sysc 8",
                "    call fact    ; sysc 8",
                "    add esp, 4    ; sysc 8",
                "    mov esp, ebp    ; sysc 8",
                "    pop ebp    ; sysc 8",
                "    ret    ; sysc 8",
                "    mov esp, ebp    ; sysc 7",
                "    pop ebp    ; sysc 7",
                "    ret    ; sysc 7",
                "");
        assertEquals(expected, generate(source));
    }

    // --- recursion ---

    @Test
    void recursionFactorial() throws Exception {
        String source = String.join("\n",
                "int fact(int n) {",
                "  if (n <= 1) {",
                "    return 1;",
                "  }",
                "  return n * fact(n - 1);",
                "}",
                "int main() {",
                "  return fact(5);",
                "}");
        assertEquals(120, runForExitCode(source));
    }

    @Test
    void recursionFibonacci() throws Exception {
        String source = String.join("\n",
                "int fib(int n) {",
                "  if (n < 2) {",
                "    return n;",
                "  }",
                "  return fib(n - 1) + fib(n - 2);",
                "}",
                "int main() {",
                "  return fib(10);",
                "}");
        assertEquals(55, runForExitCode(source));
    }

    // --- pointers and arrays ---

    @Test
    void pointerArithmetic() throws Exception {
        String source = String.join("\n",
                "int main() {",
                "  int data[4];",
                "  int i = 0;",
                "  int* p = &data[0];",
                "  while (i < 4) {",
                "    *p = i * 10;",
                "    p = p + 1;",
                "    i = i + 1;",
                "  }",
                "  int* low = &data[0];",
                "  p = &data[3];",
                "  int* high = p;",
                "  if (*high != 30) {",
                "    return 1;",
                "  }",
                "  p = p - 2;",
                "  if (*p != 10) {",
                "    return 2;",
                "  }",
                "  if (data[2] != 20) {",
                "    return 3;",
                "  }",
                "  if (!(low < high) || high <= low) {",
                "    return 4;",
                "  }",
                "  if (low > high || low >= high) {",
                "    return 5;",
                "  }",
                "  if (low != &data[0]) {",
                "    return 6;",
                "  }",
                "  if (high - low != 3) {",
                "    return 7;",
                "  }",
                "  return 42;",
                "}");
        assertEquals(42, runForExitCode(source));
    }

    /**
     * Golden listing of array indexing: the array {@code a[3]} owns
     * three slots, its base is the first element, and {@code a[1]}
     * sits at {@code base + 4}.
     */
    @Test
    void goldenPointerAndArrayListing() throws Exception {
        String source = String.join("\n",
                "int main() {",
                "  int a[3];",
                "  int* p = &a[1];",
                "  *p = 7;",
                "  return a[1];",
                "}");
        String expected = String.join("\n",
                "section .text",
                "_start:",
                "    call main",
                "    mov ebx, eax    ; exit code from main",
                "    mov eax, 1      ; syscall exit",
                "    int 0x80",
                "    hlt",
                "main:",
                "    push ebp    ; sysc 1",
                "    mov ebp, esp    ; sysc 1",
                "    sub esp, 16    ; sysc 1",
                "    lea eax, [ebp-12]    ; sysc 3",
                "    push eax    ; sysc 3",
                "    mov eax, 1    ; sysc 3",
                "    mov ecx, eax    ; sysc 3",
                "    pop eax    ; sysc 3",
                "    shl ecx, 2    ; sysc 3",
                "    add eax, ecx    ; sysc 3",
                "    mov [ebp-16], eax    ; sysc 3",
                "    mov eax, [ebp-16]    ; sysc 4",
                "    push eax    ; sysc 4",
                "    mov eax, 7    ; sysc 4",
                "    mov ecx, eax    ; sysc 4",
                "    pop eax    ; sysc 4",
                "    mov [eax], ecx    ; sysc 4",
                "    lea eax, [ebp-12]    ; sysc 5",
                "    push eax    ; sysc 5",
                "    mov eax, 1    ; sysc 5",
                "    mov ecx, eax    ; sysc 5",
                "    pop eax    ; sysc 5",
                "    shl ecx, 2    ; sysc 5",
                "    add eax, ecx    ; sysc 5",
                "    mov eax, [eax]    ; sysc 5",
                "    mov esp, ebp    ; sysc 5",
                "    pop ebp    ; sysc 5",
                "    ret    ; sysc 5",
                "    mov esp, ebp    ; sysc 1",
                "    pop ebp    ; sysc 1",
                "    ret    ; sysc 1",
                "");
        assertEquals(expected, generate(source));
    }

    // --- char and strings ---

    @Test
    void charArraysAndStringLiteral() throws Exception {
        String source = String.join("\n",
                "int main() {",
                "  char name[6];",
                "  char* greeting = \"Hi!\";",
                "  int i = 0;",
                "  while (i < 3) {",
                "    name[i] = greeting[i];",
                "    i = i + 1;",
                "  }",
                "  if (name[0] != 'H' || name[1] != 'i') {",
                "    return 1;",
                "  }",
                "  if (name[2] != '!' || greeting[3] != 0) {",
                "    return 2;",
                "  }",
                "  return 42;",
                "}");
        assertEquals(42, runForExitCode(source));
    }

    @Test
    void charArithmetic() throws Exception {
        String source = String.join("\n",
                "int main() {",
                "  char c = 'a';",
                "  c = c + 1;",
                "  if (c == 'b') {",
                "    return 42;",
                "  }",
                "  return 9;",
                "}");
        assertEquals(42, runForExitCode(source));
    }

    @Test
    void stringOutputViaAsmBlock() throws Exception {
        String source = String.join("\n",
                "char* msg = \"Hello!\";",
                "int main() {",
                "  asm {",
                "    mov eax, 2",
                "    mov ebx, [msg]",
                "    mov ecx, 6",
                "    int 0x80",
                "  }",
                "  return 0;",
                "}");
        Program program = assembler.assemble(generate(source));
        Loader loader = new Loader(RAM);
        runForExitCode(source, loader);
        assertEquals("Hello!", loader.getConsole().getOutputText());
    }

    /**
     * Golden listing of string output through an {@code asm} block:
     * the literal becomes NUL-terminated bytes in {@code .data}, the
     * global stores its address, and the asm lines pass through
     * verbatim.
     */
    @Test
    void goldenStringOutputListing() throws Exception {
        String source = String.join("\n",
                "char* msg = \"Hi\";",
                "int main() {",
                "  asm {",
                "    mov eax, 2",
                "    mov ebx, [msg]",
                "    mov ecx, 3",
                "    int 0x80",
                "  }",
                "  return 0;",
                "}");
        String expected = String.join("\n",
                "section .text",
                "_start:",
                "    call main",
                "    mov ebx, eax    ; exit code from main",
                "    mov eax, 1      ; syscall exit",
                "    int 0x80",
                "    hlt",
                "main:",
                "    push ebp    ; sysc 2",
                "    mov ebp, esp    ; sysc 2",
                "    mov eax, 2",
                "    mov ebx, [msg]",
                "    mov ecx, 3",
                "    int 0x80",
                "    mov eax, 0    ; sysc 9",
                "    mov esp, ebp    ; sysc 9",
                "    pop ebp    ; sysc 9",
                "    ret    ; sysc 9",
                "    mov esp, ebp    ; sysc 2",
                "    pop ebp    ; sysc 2",
                "    ret    ; sysc 2",
                "section .data",
                "msg:",
                "    dd .Str1",
                ".Str1:",
                "    db 72, 105, 0",
                "");
        assertEquals(expected, generate(source));
    }
}