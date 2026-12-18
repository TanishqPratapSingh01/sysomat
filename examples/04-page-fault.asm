; 04: The first data read faults, the handler loads the page and retries.
section .text
start:
    mov eax, [value]
    mov ebx, eax
    mov eax, 1
    int 0x80
section .data
value:
    dd 7
