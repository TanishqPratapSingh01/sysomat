# EDU32 Instruction Set Architecture (ISA)

Status: draft, binding for tasks T1.3/T1.4 and following (AGENTS.md).
Deviations from the 80386 are marked as *deviation* and are binding for
this project.

This document describes the EDU32 profile: a simplified, 80386-oriented
instruction set with fixed-length instructions, no segmenting, no GDT and
no `esi`/`edi`. Names, bit positions and vector numbers follow the 80386
wherever possible; every deviation is listed here (AGENTS.md section 4).

## 1. Instruction format

Every instruction has a fixed length of **16 bytes** and instructions are
**16-byte aligned** (*deviation*: the 80386 uses variable length). Fixed
length keeps instructions from crossing page boundaries and makes fetch,
breakpoints and disassembly trivial.

```
Byte 0      opcode
Byte 1      bits 0-3: reg field (register code)
            bits 4-7: addressing mode
Byte 2      bits 0-3: base register code
            bits 4-7: index register code
Byte 3      control bits (see 1.1)
Bytes 4-7   disp32 (signed, little endian)
Bytes 8-11  imm32 (little endian)
Bytes 12-15 reserved, ignored (must be zero)
```

All multi-byte fields are little endian.

### 1.1 Control bits (byte 3)

| Bits | Meaning |
|---|---|
| 0-1 | scale code for mode `INDEX`: 0=1, 1=2, 2=4 (3 is invalid, causes #UD) |
| 2-3 | operand width for `movzx`/`movsx`: 0=8 bit, 1=16 bit (2, 3 invalid) |
| 4 | `IMM`: the source operand is the imm32 field; the destination is chosen by `DIR` and mode as usual |
| 5 | `DIR`: arithmetic/logic direction: 0 = `rm OP= reg`, 1 = `reg OP= rm` |
| 6 | count source for shifts: 0 = imm8 (low byte of imm32), 1 = `cl` |
| 7 | reserved, must be zero |

### 1.2 Addressing modes (byte 1, bits 4-7)

| Code | Mode | Operand |
|---|---|---|
| 0 | `REG` | register operand (see 1.4) |
| 1 | `ABS` | `[disp32]` |
| 2 | `BASE` | `[base]` |
| 3 | `BASE_DISP` | `[base+disp32]` |
| 4 | `INDEX` | `[base+index*scale+disp32]` |
| 5-7 | unused, cause #UD | - |

### 1.3 Register codes (byte 1 reg field, byte 2 base/index fields)

| Code | Register | Notes |
|---|---|---|
| 0 | `eax` | |
| 1 | `ebx` | |
| 2 | `ecx` | |
| 3 | `edx` | |
| 4 | `ebp` | |
| 5 | `esp` | |
| 6, 7 | reserved | invalid, cause #UD |
| 8 | `al` | low byte of `eax`, 8-bit operands only |
| 9 | `bl` | low byte of `ebx`, 8-bit operands only |
| 10 | `cl` | low byte of `ecx`, 8-bit operands only |
| 11 | `dl` | low byte of `edx`, 8-bit operands only |
| 12-15 | unused | invalid, cause #UD |

There are no 16-bit register codes; 16-bit `movzx`/`movsx` sources are
memory operands only. Invalid register codes cause #UD.

### 1.4 Operand rules

- Operand width is 32 bit. 8-bit operands exist only as `movzx`/`movsx`
  sources and as the destination of `mov [mem], al|bl|cl|dl` stores.
- Mode `REG` (0):
  - single-operand instructions (`inc`, `dec`, `neg`, `not`, `push`,
    `pop`, `div`, `idiv`, shifts with register count, ...) name their
    operand through the **reg field**;
  - two-operand instructions with an rm operand (`mov rm, r`,
    `mov r, rm`, `xchg`, the arithmetic/logic family) name the rm-side
    register through the **base field**, the other operand through the
    **reg field**.
- The `IMM` control bit makes the imm32 field the source operand; the
  destination is then the reg field (`DIR=1`) or the rm operand
  (`DIR=0`).
- `lea` requires a memory mode (1-4).
- Jump targets: mode `REG`/memory modes give an indirect target (the
  operand value is the new `eip`); a jump with the `IMM` bit set is a
  PC-relative jump: `eip = next instruction address + imm32`.

## 2. Flags (eflags)

Only the flags of AGENTS.md section 4.1 exist: CF (bit 0), ZF (6),
SF (7), IF (9), OF (11). AF and PF do not exist in EDU32 (*deviation*:
the 80386 has them).

| Instruction | CF | OF | SF | ZF |
|---|---|---|---|---|
| add/sub/cmp | unsigned overflow | signed overflow | result sign | result zero |
| inc/dec | unchanged | signed overflow | result sign | result zero |
| neg | `x != 0` | `x == 0x80000000` | result sign | result zero |
| and/or/xor/test | 0 | 0 | result sign | result zero |
| shl/shr/sar | last bit shifted out (count > 0) | see 2.1 | result sign | result zero |
| mov and friends, push/pop, jmp/call/ret | unchanged | unchanged | unchanged | unchanged |

`div`/`idiv` and `cdq` do not affect flags.

### 2.1 Shift overflow definition (EDU32)

For a shift count `n` (masked to 5 bits, `n = count & 31`):

- `n == 0`: SF/ZF update from the unchanged value, CF/OF unchanged.
- `n > 0`: CF = last bit shifted out.
- `n == 1`:
  - `shl`: OF = MSB(result) XOR CF
  - `shr`: OF = MSB(source) XOR MSB(result)
  - `sar`: OF = 0
- `n > 1`: OF = 0.

## 2.2 Exceptions and vectors

| Vector | Exception | Cause |
|---|---|---|
| 0 | #DE | divide by zero or quotient overflow in `div`/`idiv` |
| 6 | #UD | invalid opcode, invalid register code, invalid addressing mode, invalid operand combination |
| 8 | #DF | double fault during exception delivery (task T2.1) |
| 13 | #GP | privileged instruction in ring 3, invalid gate access (tasks T1.4, T2.1) |
| 14 | #PF | invalid or protected page access (task T3.1) |

Exceptions are precise: the faulting instruction leaves no partial
changes, `eip` points at it, and after delivery it is repeated (AGENTS.md
section 4.3). Until the IDT exists (T2.1), faults propagate out of
`step()` as typed Java exceptions.

## 3. Opcode table

The authoritative opcode numbers are the constants in
`de.hawhhamburg.sysomat.machine.cpu.OpCodes`. "T1.3" means implemented by
task T1.3, "T1.4" by task T1.4, and so on.

### 3.1 Transfer and stack

| Opcode | Mnemonic | Operands | Task |
|---|---|---|---|
| 0x00 | `nop` | - | T1.4 |
| 0x01 | `mov` | `rm, r`; with IMM bit: `rm, imm32` | T1.3 |
| 0x02 | `mov` | `r, rm` | T1.3 |
| 0x04 | `movzx` | `r, rm8` or `r, rm16` (width bits) | T1.3 |
| 0x05 | `movsx` | `r, rm8` or `r, rm16` (width bits) | T1.3 |
| 0x06 | `lea` | `r, m` (memory mode required) | T1.3 |
| 0x07 | `xchg` | `r, rm` | T1.3 |
| 0x08 | `push` | `rm` | T1.4 |
| 0x09 | `pop` | `rm` | T1.4 |

### 3.2 Arithmetic and logic

| Opcode | Mnemonic | Operands | Task |
|---|---|---|---|
| 0x10 | `add` | `rm, r` / `reg, rm` / `rm, imm` / `reg, imm` (DIR, IMM) | T1.3 |
| 0x11 | `sub` | as `add` | T1.3 |
| 0x12 | `cmp` | as `add`, no write-back, DIR ignored | T1.3 |
| 0x13 | `and` | as `add` | T1.3 |
| 0x14 | `or` | as `add` | T1.3 |
| 0x15 | `xor` | as `add` | T1.3 |
| 0x16 | `test` | as `add`, no write-back, DIR ignored | T1.3 |
| 0x17 | `inc` | `rm` | T1.3 |
| 0x18 | `dec` | `rm` | T1.3 |
| 0x19 | `neg` | `rm` | T1.3 |
| 0x1A | `not` | `rm` | T1.3 |
| 0x1B | `imul` | `r, rm` (signed, two operands) | T1.3 |
| 0x1C | `div` | `rm` (unsigned, `edx:eax`) | T1.3 |
| 0x1D | `idiv` | `rm` (signed, `edx:eax`) | T1.3 |
| 0x1E | `cdq` | - | T1.3 |
| 0x20 | `shl` | `rm, count` (count: imm8 or `cl`) | T1.3 |
| 0x21 | `shr` | `rm, count` | T1.3 |
| 0x22 | `sar` | `rm, count` | T1.3 |

### 3.3 Jumps and calls

Jump operand rules per section 1.4. Condition codes use the EDU32 flags.

| Opcode | Mnemonic | Condition | Task |
|---|---|---|---|
| 0x30 | `jmp` | always | T1.4 |
| 0x31 | `je` / `jz` | ZF = 1 | T1.4 |
| 0x32 | `jne` / `jnz` | ZF = 0 | T1.4 |
| 0x33 | `jl` | SF != OF (signed less) | T1.4 |
| 0x34 | `jg` | ZF = 0 and SF == OF (signed greater) | T1.4 |
| 0x35 | `jle` | ZF = 1 or SF != OF (signed less or equal) | T1.4 |
| 0x36 | `jge` | SF == OF (signed greater or equal) | T1.4 |
| 0x37 | `ja` | CF = 0 and ZF = 0 (unsigned above) | T1.4 |
| 0x38 | `jae` / `jnb` | CF = 0 (unsigned above or equal) | T1.4 |
| 0x39 | `jb` / `jc` | CF = 1 (unsigned below) | T1.4 |
| 0x3A | `jbe` | CF = 1 or ZF = 1 (unsigned below or equal) | T1.4 |
| 0x40 | `call` | pushes return address, jumps | T1.4 |
| 0x41 | `ret` | pops return address into `eip` | T1.4 |

### 3.4 System

| Opcode | Mnemonic | Notes | Task |
|---|---|---|---|
| 0x50 | `int n` | `n` = low byte of imm32; allowed from ring 3 if the gate has DPL 3 | T2.1 |
| 0x51 | `iret` | privileged | T2.1 |
| 0x52 | `hlt` | privileged; IF=1 waits for next interrupt, IF=0 stops | T1.4 |
| 0x53 | `cli` | privileged, IF = 0 | T1.4 |
| 0x54 | `sti` | privileged, IF = 1 | T1.4 |
| 0x55 | `lidt` | privileged, loads `idtr` from memory operand | T2.1 |
| 0x56 | `in` | `in eax, port`; port = imm8 or `edx`; privileged | T2.2 |
| 0x57 | `out` | `out port, eax`; port = imm8 or `edx`; privileged | T2.2 |

## 4. Events

Instructions report state-relevant steps as events with old and new
values (AGENTS.md section 6). The CPU emits:

- `RegisterWriteEvent` when a register changes (writes of the same value
  emit no event),
- `MemoryReadEvent` / `MemoryWriteEvent` for every data memory operand
  (instruction fetch does not emit events),
- `StateChangeEvent` when the CPU execution state changes (`hlt`).

Within one instruction the events appear in execution order: operand
reads first, then flag updates, then result write-back, and last the
`eip` advance.

Golden tests compare the event sequence as text plus the final machine
state.

## 5. Logical time

The logical clock counts executed instructions and idle cycles, never
wall-clock time (AGENTS.md section 4.7). With the same start state,
configuration and external input the event sequence is identical.