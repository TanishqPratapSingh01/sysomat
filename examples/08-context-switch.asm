; 08: Load twice: each process writes A, yields, writes B and exits.
section .text
start:
    mov eax, 2
    mov ebx, msgA
    mov ecx, 1
    int 0x80
    mov eax, 3
    int 0x80
    mov eax, 2
    mov ebx, msgB
    mov ecx, 1
    int 0x80
    mov eax, 1
    xor ebx, ebx
    int 0x80
section .data
msgA:
    db 65
msgB:
    db 66
