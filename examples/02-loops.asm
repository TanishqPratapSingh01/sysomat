; 02: Sum 1..5 with a conditional loop, then exit(15).
section .text
start:
    mov ecx, 1
    xor eax, eax
loop:
    add eax, ecx
    inc ecx
    cmp ecx, 6
    jl loop
    mov ebx, eax
    mov eax, 1
    int 0x80
