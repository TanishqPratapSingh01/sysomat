; 05: Three data pages form the working set; p1 is evicted and reloaded.
section .text
start:
    mov eax, [p1]
    mov eax, [p2]
    mov eax, [p1]
    mov eax, [p3]
    mov eax, [p1]
    cmp eax, 11
    jne bad
    xor ebx, ebx
    jmp exit
bad:
    mov ebx, 99
exit:
    mov eax, 1
    int 0x80
section .data
p1:
    dd 11
org 0x402000
p2:
    dd 22
org 0x403000
p3:
    dd 33
