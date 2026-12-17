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
section 4.3). Delivery through the IDT is described in section 5; a
fault without any handler cascades to #DF and, when that fails too,
leaves the machine in the `CRASHED` state.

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
`eip` advance. Exception and interrupt delivery (section 5) emits the
events of the frame pushes and the register updates; IDT reads do not
emit events, they are control transfers like instruction fetch. The
CPL change of a ring switch or `iret` is silent, there is no CPL
register event.

Golden tests compare the event sequence as text plus the final machine
state.

## 5. Interrupts, exceptions and the IDT

### 5.1 The IDT

The IDT holds 256 entries of 8 bytes each: handler address (4 bytes) and
flags (4 bytes). Flags bit 0 is the present bit, bits 1-2 are the DPL,
the remaining bits are unused. (Deviation from the 80386: no selector
and no gate types.) `lidt` (privileged) loads the table base from its
memory operand: the operand cell holds the base directly, EDU32 has no
6-byte pseudo-descriptor.

### 5.2 Trap frames

On delivery the machine builds a trap frame on the stack. From low to
high addresses:

```
ring switch:  eip, cs, eflags, savedEsp, savedSs, [errorCode]
same level:   eip, cs, eflags, [errorCode]
```

`cs`/`ss` are pseudo-selectors (kernel 0x08/0x10, user 0x1B/0x23);
EDU32 has no cs/ss registers, so the saved values are constants and
`iret` discards `savedSs`. The error code sits above `eflags`
(deviation from the 80386, where it sits below `eip`); `iret` ignores
it. The frame base is the `esp` after the pushes.

On a ring switch (CPL 3 to 0) the machine first reloads `esp` with
`ksp` (the TSS replacement of AGENTS.md section 4.1), then pushes the
frame onto the kernel stack and sets CPL 0; `ksp` itself is unchanged.
IF is cleared on entry, the entry eflags live in the frame.

### 5.3 Delivery

1. A present IDT entry runs the guest handler: the frame is built and
   `eip` is set to the handler address.
2. Otherwise a registered Java handler runs on the frame; after it
   returns, the machine restores `eip`, `eflags`, the CPL from the
   frame's code selector and, on a ring switch, the user stack pointer
   from the (possibly edited) frame, exactly like an implicit `iret`.
3. Otherwise the delivery fails: the exception cascades to #DF (vector
   8, error code 0); when #DF fails too, the machine enters the
   `CRASHED` state and no longer executes.

`int n` checks its gate first: from ring 3 the gate DPL must be 3, and
a vector without any gate raises #GP with error code `n*8+2`. The gate
is the IDT entry when present, otherwise the Java registration.
External interrupts are delivered between instructions, only when IF=1,
and the lowest vector goes first when several are pending. A pending
interrupt also wakes a waiting CPU.

### 5.4 iret

`iret` (privileged) restores `eip`, `eflags` and the CPL from the code
selector at `[esp..]`; an invalid selector raises #GP with error code
0. When the new CPL is 3, `esp` comes from `savedEsp`. Returning from
a guest #DF handler enters `CRASHED` after the restore.

### 5.5 Deviations from the 80386

- The error code sits above `eflags` in the trap frame; `iret` ignores it.
- IDT entries are 8 bytes (address + flags), not gate descriptors;
  `lidt` loads the base directly from memory.
- No cs/ss registers: pseudo-selectors are constants and a ring switch
  reloads `ksp` instead of a TSS.
- #DF carries error code 0.

## 6. Devices, ports and MMIO

### 6.1 Device model

Devices (timer, console, swap) own 32-bit registers that are reachable
through I/O ports and through memory-mapped addresses with identical
effect (AGENTS.md section 4.5). Register `i` of a device with port base
`P` and MMIO base `M` sits at port `P + i` and at address `M + 4*i`.

The `DeviceBus` serves device registers from the MMIO ranges and
everything else from RAM. Device accesses are 32-bit and aligned: byte
accesses and unaligned word accesses inside a device range raise a
range exception. Because MMIO works through ordinary loads and stores,
ring-3 code can reach the console without `in`/`out`.

### 6.2 in / out

`in eax, port` and `out port, eax` are privileged; ring 3 raises #GP
with error code 0. The port is the imm32 field when the IMM bit is set,
otherwise `edx`; ports are 8-bit (`port & 0xFF`). Reads of unknown ports
return zero, writes to unknown ports are ignored. `in` writes eax and so
emits a register event; `out` emits no device event, the effect is
visible in the device state.

### 6.3 Timer

| Register | Port | MMIO | Effect |
|---|---|---|---|
| Reload | 0x40 | 0xF0000000 | instruction ticks per interrupt; writing also loads the counter |
| Control | 0x41 | 0xF0000004 | bit 0 enables the timer |
| Remaining | 0x42 | 0xF0000008 | read-only remaining counter |

The timer ticks once per instruction step, never on interrupt delivery
or idle cycles. When the counter reaches zero the device fires vector
32 and reloads the counter, so interrupts arrive every `reload` ticks;
a reload of zero fires on every tick. The queryable next due time is
the remaining counter (or -1 while disabled). A negative reload value
from a port write is ignored.

### 6.4 Console

| Register | Port | MMIO | Effect |
|---|---|---|---|
| Data | 0x60 | 0xF0001000 | write: append the low byte to the output buffer; read: 0 |
| Status | 0x61 | 0xF0001004 | read: ready (1); write: ignored |

The output buffer is observable (tests and the UI read it); there is no
rendering and no flow control in the simulation. Keyboard input is a
backlog item: reading the data register returns zero until then. Since
the console sits behind MMIO, ring-3 code writes it with ordinary
stores; `out` stays privileged.

## 7. Logical time

The logical clock counts executed instructions and idle cycles, never
wall-clock time (AGENTS.md section 4.7). With the same start state,
configuration and external input the event sequence is identical.