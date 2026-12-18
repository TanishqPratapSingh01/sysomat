; 06: Read once, read from the TLB, flush externally at afterSecond, read again.
section .text
start:
    mov eax, [value]
afterFirst:
    mov eax, [value]
afterSecond:
    mov eax, [value]
afterThird:
    mov ebx, eax
    mov eax, 1
    int 0x80
section .data
value:
    dd 7
