; 12: out is privileged in ring 3: the process ends with #GP (vector 13).
section .text
start:
    mov eax, 65
    out 0x60, eax
    mov eax, 1
    xor ebx, ebx
    int 0x80
