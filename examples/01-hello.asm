; 01: Hello World over the write syscall, then exit(0).
section .text
start:
    mov eax, 2
    mov ebx, message
    mov ecx, 12
    int 0x80
    mov eax, 1
    xor ebx, ebx
    int 0x80
section .data
message:
    db 72, 101, 108, 108, 111, 32, 87, 111, 114, 108, 100, 10
