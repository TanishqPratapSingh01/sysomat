; 07: sleep(2) blocks until two timer interrupts, then write "T" and exit(0).
section .text
start:
    mov eax, 4
    mov ebx, 2
    int 0x80
    mov eax, 2
    mov ebx, message
    mov ecx, 1
    int 0x80
    mov eax, 1
    xor ebx, ebx
    int 0x80
section .data
message:
    db 84
