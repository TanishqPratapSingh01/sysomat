; 03: Call twice(21) with one stack argument, then exit(42).
section .text
start:
    mov eax, 21
    push eax
    call twice
    add esp, 4
    mov ebx, eax
    mov eax, 1
    int 0x80
twice:
    push ebp
    mov ebp, esp
    mov eax, [ebp+8]
    shl eax, 1
    pop ebp
    ret
